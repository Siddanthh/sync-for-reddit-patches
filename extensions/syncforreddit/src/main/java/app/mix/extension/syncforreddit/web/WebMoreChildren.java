/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.extension.syncforreddit.web;

import android.util.JsonReader;
import android.util.JsonToken;
import android.util.Log;

import app.mix.extension.reddit.Diagnostics;


import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.io.StringReader;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Arrays;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.FutureTask;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

import okhttp3.FormBody;
import okhttp3.Interceptor;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Answers Sync's blocked load-more with the web session: /api/morechildren.json accepts its
 * cookies and modhash, without the app's bearer, and returns the usual comment objects.
 */
final class WebMoreChildren {
    private static final String TAG = "MixWebSession";
    private static final String TRACE = "MixSyncLoadMore";
    private static final String PATH = "/api/morechildren";
    private static final String URL = RedditWeb.OAUTH_BASE + PATH + ".json";
    private static final String ME = WebSessionIdentity.URL;

    private static final OkHttpClient CLIENT = new OkHttpClient.Builder()
            .connectTimeout(15, TimeUnit.SECONDS)
            .readTimeout(20, TimeUnit.SECONDS)
            .followRedirects(false)
            .build();
    private static final Object SESSIONS = new Object();
    private static Prepared cached;
    private static Flight checking;
    private static final ExecutorService PREPARE = Executors.newSingleThreadExecutor();
    private static final AtomicBoolean PREPARING = new AtomicBoolean();
    private static final Object EARLY_LOCK = new Object();
    private static byte[] earlyBearer;

    static void prepareEarly(Request request) {
        String bearer = request.header("Authorization");
        if (bearer == null || PREPARING.get()) return;
        byte[] key = fingerprint(bearer);
        synchronized (EARLY_LOCK) {
            if (Arrays.equals(key, earlyBearer)) return;
            earlyBearer = key;
            prepare(request);
        }
    }

    /**
     * Runs the account check and modhash fetch when a thread opens, so its first load-more
     * doesn't wait for them. Both are cached for later requests.
     */
    static void prepare(Request thread) {
        if (Diagnostics.tracing()) Diagnostics.trace(TRACE, "prepare requested bearer=" + (thread.header("Authorization") != null));
        if (thread.header("Authorization") == null || !PREPARING.compareAndSet(false, true)) return;
        PREPARE.execute(() -> {
            long started = android.os.SystemClock.elapsedRealtime();
            try {
                Prepared prepared = prepared(thread, request -> CLIENT.newCall(request).execute());
                if (Diagnostics.tracing()) Diagnostics.trace(TRACE, "prepared ms=" + (android.os.SystemClock.elapsedRealtime() - started)
                        + " ok=" + (prepared != null));
            } catch (IOException | RuntimeException error) {
                Log.w(TAG, "web session load-more preparation failed: " + error.getClass().getSimpleName());
            } finally {
                PREPARING.set(false);
            }
        });
    }

    static Response handle(Interceptor.Chain chain, Request request, String form) throws IOException {
        if (!PATH.equals(request.url().encodedPath()) || form == null) return null;
        String link = RequestForms.param(form, "link_id");
        String children = RequestForms.param(form, "children");
        if (link == null || children == null) return null;
        // No website login: wait for automatic sign-in, or fail at once without a per-tap identity request.
        if (!WebSessionHealth.ensureSignedIn()) return null;
        long started = android.os.SystemClock.elapsedRealtime();
        Prepared prepared;
        try {
            prepared = prepared(request, chain::proceed);
        } catch (IOException error) {
            Log.w(TAG, "web session identity check failed: " + error.getClass().getSimpleName());
            return null;
        }
        if (Diagnostics.tracing()) Diagnostics.trace(TRACE, "session ms=" + (android.os.SystemClock.elapsedRealtime() - started)
                + " ok=" + (prepared != null));
        if (prepared == null) {
            WebSessionHealth.suspect();
            return null;
        }
        if (!prepared.snapshot.current()) return null;
        String cookies = prepared.snapshot.cookies;
        String userAgent = request.header("User-Agent");
        long posted = android.os.SystemClock.elapsedRealtime();
        FormBody.Builder body = new FormBody.Builder()
                .add("api_type", "json").add("raw_json", "1").add("uh", prepared.modhash)
                .add("link_id", link).add("children", children);
        for (String name : new String[]{"sort", "limit_children", "depth", "id"}) {
            String value = RequestForms.param(form, name);
            if (value != null) body.add(name, value);
        }
        // Sync's query asks for profile pictures (profile_img) and media, which the replay must keep.
        String query = request.url().encodedQuery();
        String url = query == null ? URL : URL + "?" + query;
        try (Response response = CLIENT.newCall(cookieRequest(url, cookies, userAgent).post(body.build()).build()).execute()) {
            String text = response.body() == null ? null : response.body().string();
            if (Diagnostics.tracing()) Diagnostics.trace(TRACE, "post ms=" + (android.os.SystemClock.elapsedRealtime() - posted)
                    + " code=" + response.code() + " bytes=" + (text == null ? 0 : text.length()));
            // Account changes during the POST must not invalidate the new session.
            if (!prepared.snapshot.current()) return null;
            if (!response.isSuccessful() || !hasThings(text)) {
                Log.w(TAG, "web session morechildren failed: HTTP " + response.code());
                if (response.code() == 403) {
                    synchronized (SESSIONS) {
                        if (cached == prepared) cached = null;
                    }
                }
                if (response.code() == 401 || response.code() == 403) WebSessionHealth.suspect();
                return null;
            }
            if (!prepared.snapshot.current()) return null;
            return new Response.Builder().request(request).protocol(Protocol.HTTP_1_1)
                    .code(200).message("WebSession").header("Content-Type", "application/json")
                    .body(ResponseBody.create(text, MediaType.get("application/json"))).build();
        } catch (IOException error) {
            Log.w(TAG, "web session morechildren unavailable: " + error.getClass().getSimpleName());
            return null;
        }
    }


    private static boolean hasThings(String text) {
        if (text == null) return false;
        try (JsonReader reader = new JsonReader(new StringReader(text))) {
            boolean found = false;
            reader.beginObject();
            while (reader.hasNext()) {
                if (!"json".equals(reader.nextName()) || reader.peek() != JsonToken.BEGIN_OBJECT) {
                    reader.skipValue();
                    continue;
                }
                reader.beginObject();
                while (reader.hasNext()) {
                    String name = reader.nextName();
                    if ("errors".equals(name)) {
                        if (reader.peek() != JsonToken.BEGIN_ARRAY) return false;
                        reader.beginArray();
                        if (reader.hasNext()) return false;
                        reader.endArray();
                    } else if ("data".equals(name) && reader.peek() == JsonToken.BEGIN_OBJECT) {
                        reader.beginObject();
                        while (reader.hasNext()) {
                            if ("things".equals(reader.nextName())) {
                                if (reader.peek() != JsonToken.BEGIN_ARRAY) return false;
                                found = true;
                            }
                            // Consume the entire value so a truncated array cannot pass.
                            reader.skipValue();
                        }
                        reader.endObject();
                    } else {
                        reader.skipValue();
                    }
                }
                reader.endObject();
            }
            reader.endObject();
            return found && reader.peek() == JsonToken.END_DOCUMENT;
        } catch (IOException | IllegalStateException error) {
            return false;
        }
    }

    private static Request.Builder cookieRequest(String url, String cookies, String userAgent) {
        return new Request.Builder().url(url).header("Cookie", cookies)
                .header("User-Agent", userAgent == null ? "" : userAgent);
    }

    private static String session(String cookies) {
        for (String item : cookies.split(";")) {
            String cookie = item.trim();
            if (cookie.startsWith("reddit_session=")) return cookie;
        }
        return cookies;
    }

    /** The cookie-only /api/me.json response verifies the same snapshot that supplies the modhash. */
    private static Prepared verify(Snapshot snapshot, Request request, WebSessionFallbackInterceptor.Caller caller)
            throws IOException, JSONException {
        if (!snapshot.account.equalsIgnoreCase(WebSessionFallbackInterceptor.appAccount(caller, request))
                || !snapshot.current()) return null;
        Request me = cookieRequest(ME, snapshot.cookies, request.header("User-Agent")).get().build();
        try (Response response = CLIENT.newCall(me).execute()) {
            if (!response.isSuccessful() || response.body() == null) return null;
            JSONObject data = new JSONObject(response.body().string()).optJSONObject("data");
            if (data == null || !snapshot.account.equalsIgnoreCase(data.optString("name"))) return null;
            String modhash = data.optString("modhash");
            if (modhash.isEmpty() || !snapshot.current()) return null;
            return new Prepared(snapshot, modhash);
        }
    }

    private static Prepared prepared(Request request, WebSessionFallbackInterceptor.Caller caller) throws IOException {
        String bearer = request.header("Authorization");
        String account = WebCredentials.currentAccount();
        if (bearer == null || account == null) return null;
        String cookies = WebViewTransport.accountCookies();
        if (cookies == null) return null;
        Snapshot snapshot = new Snapshot(account, cookies, bearer);
        if (!snapshot.current()) return null;
        Flight flight;
        boolean start;
        synchronized (SESSIONS) {
            if (cached != null && cached.snapshot.matches(snapshot)) return cached;
            start = checking == null || !Arrays.equals(checking.key, snapshot.key);
            if (start) checking = new Flight(snapshot, request, caller);
            flight = checking;
        }
        if (start) flight.task.run();
        try {
            Prepared result = flight.task.get();
            if (result == null || !snapshot.current()) return null;
            synchronized (SESSIONS) {
                if (checking == flight) cached = result;
            }
            return result;
        } catch (InterruptedException error) {
            Thread.currentThread().interrupt();
            return null;
        } catch (ExecutionException error) {
            if (error.getCause() instanceof IOException) throw (IOException) error.getCause();
            Log.w(TAG, "web session preparation failed: " + error.getCause().getClass().getSimpleName());
            return null;
        } finally {
            synchronized (SESSIONS) {
                if (checking == flight && flight.task.isDone()) checking = null;
            }
        }
    }

    private static final class Snapshot {
        final String account;
        final String cookies;
        final String session;
        final byte[] key;

        Snapshot(String account, String cookies, String bearer) {
            this.account = account;
            this.cookies = cookies;
            this.session = session(cookies);
            this.key = fingerprint(account + '\0' + bearer + '\0' + cookies);
        }

        boolean current() {
            return account.equalsIgnoreCase(WebCredentials.currentAccount())
                    && session.equals("reddit_session=" + WebViewTransport.sessionCookie());
        }

        boolean matches(Snapshot other) {
            return Arrays.equals(key, other.key);
        }
    }

    private static final class Prepared {
        final Snapshot snapshot;
        final String modhash;

        Prepared(Snapshot snapshot, String modhash) {
            this.snapshot = snapshot;
            this.modhash = modhash;
        }
    }

    private static final class Flight {
        final byte[] key;
        final FutureTask<Prepared> task;

        Flight(Snapshot snapshot, Request request, WebSessionFallbackInterceptor.Caller caller) {
            key = snapshot.key;
            task = new FutureTask<>(() -> verify(snapshot, request, caller));
        }
    }

    private static byte[] fingerprint(String session) {
        try {
            return MessageDigest.getInstance("SHA-256")
                    .digest(session.getBytes(StandardCharsets.UTF_8));
        } catch (NoSuchAlgorithmException error) {
            throw new IllegalStateException(error);
        }
    }
}
