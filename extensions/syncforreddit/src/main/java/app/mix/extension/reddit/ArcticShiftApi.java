/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */

package app.mix.extension.reddit;

import android.net.Uri;
import android.text.TextUtils;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

public final class ArcticShiftApi {
    private static final String LOG_TAG = "MixArchive";
    private static final String HOST = "arctic-shift.photon-reddit.com";
    private static final String BASE_URL = "https://" + HOST + "/api/";
    private static final int HTTP_TIMEOUT = 422;
    private static final int LISTING_RETRIES = Integer.parseInt(ArchivePolicy.listingRetries());
    private static final int FIRST_RETRY_DELAY_MS = 500;
    // ID calls may contain up to 500 records; a tree can contain 25,000 comments.
    // Keep the larger tree allowance separate from ordinary archive responses.
    private static final int MAX_RESPONSE_CHARS = 16 * 1024 * 1024;
    private static final int MAX_TREE_CHARS = 32 * 1024 * 1024;
    private static final Map<String, FutureTask<Map<String, JSONObject>>> flights = new HashMap<>();
    private ArcticShiftApi() {
    }

    public static boolean isArchiveUrl(String url) {
        return url != null && HOST.equalsIgnoreCase(Uri.parse(url).getHost());
    }

    public static String searchUrl(String kind, String author, Long before, int limit) {
        boolean comments = "t1".equals(kind);
        StringBuilder url = new StringBuilder(BASE_URL)
                .append(comments ? "comments/search" : "posts/search")
                .append("?author=").append(Uri.encode(author))
                .append("&limit=").append(limit).append("&sort=desc");
        if (comments) {
            url.append("&md2html=true");
        }
        if (before != null) {
            url.append("&before=").append(Math.max(0L, before - 1L));
        }
        return url.toString();
    }

    public static JSONArray postsByIds(Collection<String> ids, String fields, String userAgent)
            throws Exception {
        return byIds("posts", ids, fields, userAgent);
    }

    public static JSONArray commentsByIds(Collection<String> ids, String userAgent) throws Exception {
        return byIds("comments", ids, null, userAgent);
    }

    private static JSONArray byIds(String kind, Collection<String> ids, String fields, String userAgent)
            throws Exception {
        // Projections can change values, so they cannot populate or reuse the full record.
        String scope = fields == null ? kind : kind + ':' + fields;
        Set<String> unique = new LinkedHashSet<>(ids);
        Map<String, JSONObject> found = new HashMap<>();
        List<String> ordered = new ArrayList<>(unique);
        for (int start = 0; start < ordered.size(); start += 500) {
            List<String> batch = ordered.subList(start, Math.min(start + 500, ordered.size()));
            Map<String, JSONObject> records = sharedBatch(kind, fields, userAgent, scope, batch, false);
            if (records == null) return null;
            found.putAll(records);
        }
        JSONArray data = new JSONArray();
        for (String id : unique) {
            JSONObject item = found.get(id);
            if (item != null) data.put(item);
        }
        return data;
    }

    // The scope includes the exact field projection. These are public archive
    // records only. Never share signed-in Reddit requests through this map.
    private static Map<String, JSONObject> sharedBatch(String kind, String fields, String userAgent,
            String scope, List<String> batch, boolean fresh) throws Exception {
        String prefix = scope + '/';
        Map<String, JSONObject> found;
        int cachedCount;
        Map<String, FutureTask<Map<String, JSONObject>>> joined = new HashMap<>();
        List<String> missing = new ArrayList<>();
        FutureTask<Map<String, JSONObject>> own;
        synchronized (flights) {
            found = fresh ? new HashMap<>() : ArchiveRecords.get(scope, batch);
            cachedCount = found.size();
            for (String id : batch) {
                if (found.containsKey(id)) continue;
                FutureTask<Map<String, JSONObject>> task = flights.get(prefix + id);
                if (task == null) missing.add(id);
                else joined.put(id, task);
            }
            own = missing.isEmpty() ? null
                    : new FutureTask<>(() -> fetchBatch(kind, fields, userAgent, scope, missing, fresh));
            if (own != null) for (String id : missing) flights.put(prefix + id, own);
        }
        // Start new IDs without waiting on someone else's request. A waiter never cancels the owner.
        if (own != null) {
            try {
                own.run();
                Map<String, JSONObject> records = await(own);
                if (records == null) return null;
                for (String id : missing) found.put(id, copyRecord(records.get(id)));
            } finally {
                synchronized (flights) {
                    for (String id : missing) flights.remove(prefix + id);
                }
            }
        }
        traceBatch(kind, cachedCount, missing.size());
        if (!joined.isEmpty()) Diagnostics.trace(LOG_TAG, "archive " + kind + " joined=" + joined.size());
        for (Map.Entry<String, FutureTask<Map<String, JSONObject>>> entry : joined.entrySet()) {
            Map<String, JSONObject> records = await(entry.getValue());
            if (records == null) return null;
            String id = entry.getKey();
            found.put(id, copyRecord(records.get(id)));
        }
        return found;
    }

    // Callers may edit the returned JSON. The in-flight result must stay private.
    private static JSONObject copyRecord(JSONObject record) throws Exception {
        return record == null ? null : new JSONObject(record.toString());
    }

    private static Map<String, JSONObject> await(FutureTask<Map<String, JSONObject>> task) throws Exception {
        try {
            return task.get();
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw interrupted;
        } catch (ExecutionException failed) {
            Throwable cause = failed.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            if (cause instanceof Error) throw (Error) cause;
            throw failed;
        }
    }

    private static Map<String, JSONObject> fetchBatch(String kind, String fields, String userAgent,
                                                       String scope, List<String> missing, boolean fresh) throws Exception {
        String url = BASE_URL + kind + "/ids?ids=" + Uri.encode(TextUtils.join(",", missing), ",");
        if (fields != null) url += "&fields=" + Uri.encode(fields, ",");
        // ID batches already have independent positive and negative TTLs in ArchiveRecords.
        // A cached partial response must never extend the lifetime of a missing ID.
        JSONArray data = get(url, userAgent, 0, false);
        if (data == null) return null;
        Map<String, JSONObject> fetched = new HashMap<>();
        for (String id : missing) fetched.put(id, null);
        for (int i = 0; i < data.length(); i++) {
            JSONObject item = data.optJSONObject(i);
            if (item == null || !(item.opt("id") instanceof String))
                throw new IOException("Invalid archive ID response");
            String id = (String) item.opt("id");
            if (!fetched.containsKey(id))
                throw new IOException("Unexpected archive ID");
            fetched.put(id, item);
        }
        // A failed manual retry must not overwrite a previously usable record.
        if (!fresh || fetched.get(missing.get(0)) != null)
            ArchiveRecords.put(scope, fetched);
        return fetched;
    }

    private static void traceBatch(String kind, int disk, int network) {
        if (Diagnostics.tracing()) Diagnostics.trace(LOG_TAG, "archive " + kind
                + " disk=" + disk + " network=" + network);
    }

    public static JSONArray commentTree(String postId, String userAgent) throws Exception {
        return get(BASE_URL + "comments/tree?link_id=" + Uri.encode(postId)
                + "&limit=25000&md2html=true", userAgent);
    }

    public static JSONArray subredditPosts(String subreddit, Long before, int limit, String userAgent,
                                           boolean retryTimeout) throws Exception {
        String url = BASE_URL + "posts/search?subreddit=" + Uri.encode(subreddit)
                + "&sort=desc&limit=" + limit;
        if (before != null) {
            url += "&before=" + before;
        }
        return get(url, userAgent, retryTimeout ? LISTING_RETRIES : 0);
    }

    public static JSONArray subredditById(String id, String userAgent) throws Exception {
        return get(BASE_URL + "subreddits/ids?ids=" + Uri.encode(id), userAgent);
    }

    public static JSONArray get(String url, String userAgent) throws Exception {
        return get(url, userAgent, 0);
    }

    private static JSONArray get(String url, String userAgent, int retries) throws Exception {
        return get(url, userAgent, retries, true);
    }

    // An explicit retry may bypass a cached miss. Keep rate limiting and the
    // same transport and per-record cache as batch recovery.
    public static JSONObject retryComment(String id, String agent) throws Exception {
        return retryRecord("comments", id, agent);
    }

    public static JSONObject retryPost(String id, String agent) throws Exception {
        return retryRecord("posts", id, agent);
    }

    private static JSONObject retryRecord(String kind, String id, String agent) throws Exception {
        Map<String, JSONObject> response = sharedBatch(kind, null, agent, kind,
                java.util.Collections.singletonList(id), true);
        return response == null ? null : response.get(id);
    }

    private static JSONObject readResponse(HttpURLConnection connection, int limit) throws Exception {
        // Bound decoded text too, not only Content-Length (which may be compressed or absent).
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(
                connection.getInputStream(), StandardCharsets.UTF_8))) {
            StringBuilder text = new StringBuilder();
            char[] buffer = new char[8192];
            for (int count; (count = reader.read(buffer)) != -1; ) {
                if (count > limit - text.length())
                    throw new IOException("Archive response exceeds size limit");
                text.append(buffer, 0, count);
            }
            return new JSONObject(text.toString());
        }
    }

    private static JSONArray get(String url, String userAgent, int retries, boolean cacheResponse) throws Exception {
        URL endpoint = new URL(url);
        if (!"https".equalsIgnoreCase(endpoint.getProtocol())
                || !HOST.equalsIgnoreCase(endpoint.getHost())
                || (endpoint.getPort() != -1 && endpoint.getPort() != 443)
                || endpoint.getUserInfo() != null || !endpoint.getPath().startsWith("/api/"))
            throw new IOException("Unexpected archive endpoint");
        byte[] cached = cacheResponse ? ArchiveResponseCache.RESPONSES.get(url) : null;
        if (cached != null) {
            try {
                JSONArray data = new JSONObject(new String(cached, StandardCharsets.UTF_8)).optJSONArray("data");
                if (data != null) return data;
            } catch (org.json.JSONException malformed) {
                Log.w(LOG_TAG, "Ignoring malformed cached archive data");
            }
        }
        for (int attempt = 0; ; attempt++) {
            if (ArcticShiftRateLimit.isThrottled()) return null;
            HttpURLConnection connection = (HttpURLConnection) endpoint.openConnection();
            try {
                connection.setInstanceFollowRedirects(false);
                connection.setRequestMethod("GET");
                connection.setConnectTimeout(10_000);
                connection.setReadTimeout(20_000);
                if (userAgent != null && !userAgent.isEmpty()) {
                    connection.setRequestProperty("User-Agent", userAgent);
                }
                int status = connection.getResponseCode();
                ArcticShiftRateLimit.observe(url, status,
                        connection.getHeaderField("X-RateLimit-Reset"),
                        connection.getHeaderField("X-RateLimit-Reset-At"));
                if (status == 200) {
                    int limit = "/api/comments/tree".equals(endpoint.getPath())
                            ? MAX_TREE_CHARS : MAX_RESPONSE_CHARS;
                    JSONObject json = readResponse(connection, limit);
                    JSONArray data = json.optJSONArray("data");
                    if (cacheResponse && data != null) ArchiveResponseCache.RESPONSES.put(url,
                            json.toString().getBytes(StandardCharsets.UTF_8),
                            data.length() == 0 ? ArchivePolicy.MISS_MS : ArchivePolicy.HIT_MS);
                    return data;
                }
                Log.w(LOG_TAG, "Arctic Shift HTTP " + status + " at " + endpoint.getPath());
                if (status != HTTP_TIMEOUT || attempt >= retries) return null;
            } finally {
                connection.disconnect();
            }
            Diagnostics.trace(LOG_TAG, "banned feed retry=" + (attempt + 1));
            try {
                Thread.sleep((long) FIRST_RETRY_DELAY_MS << attempt);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                throw interrupted;
            }
        }
    }
}
