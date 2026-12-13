package app.morphe.extension.syncforreddit.http.comments;

import androidx.annotation.NonNull;
import androidx.annotation.Nullable;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.io.IOException;
import java.net.HttpURLConnection;
import app.mix.extension.syncforreddit.web.RequestForms;
import okhttp3.Call;
import java.lang.reflect.Field;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.requests.PatchedditInterceptor;
import okhttp3.HttpUrl;
import okhttp3.MediaType;
import okhttp3.OkHttpClient;
import okhttp3.Protocol;
import okhttp3.Request;
import okhttp3.RequestBody;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Loads the comments behind a "view more" from the thread, since Reddit stopped answering the
 * endpoint Sync asks.
 *
 * <p>Reddit now refuses {@code /api/morechildren} with the same block page it serves anyone it
 * will not answer, so tapping a "view more" only ever raised an error. The comments themselves
 * are still published under the thread, where {@code /comments/<link>/_/<id>} serves any comment
 * and everything hanging from it.
 *
 * <p>What is asked for is a list of sibling comments, which at the foot of a large thread is
 * well over a thousand. The first {@link #AT_ONCE} of them are fetched, each with what hangs from
 * it, all at the same time, and the rest are handed back as a fresh "more" naming exactly them,
 * so the next scroll or tap carries on from there. Whatever came back is flattened the way the
 * old endpoint answered, a list of things each naming its parent, which is what Sync rebuilds
 * the tree from.
 *
 * <p><b>Fetching the parent and cutting its answer down cannot page.</b> That was the first way
 * of doing this, and it loops at the foot of a large thread: Reddit answers a thread or a comment
 * with its first few hundred replies and has no way of being asked for the ones after them. The
 * first "load more" came back with 230 of 1,815, and every one after it asked for the remaining
 * 1,777, was sent the same 1.27 MB of replies it already had, found only the trailing "more"
 * among them, and handed that back to be asked for again, three or four seconds each time, for as
 * long as the reader stayed at the bottom. Each comment is asked for by itself instead.
 *
 * <p>The comments already on screen are deliberately left out. The old endpoint returned only
 * what was asked for, and handing back the siblings around them would draw them all twice.
 *
 * @noinspection unused
 */
public class FixMoreCommentsPatch extends PatchedditInterceptor {
    private static final String HOST = "oauth.reddit.com";
    private static final String PATH = "/api/morechildren";

    /** Reddit serves at most this many comments in one answer. */
    private static final String MOST_COMMENTS = "500";

    /**
     * How many of the comments named are fetched at a time.
     *
     * <p>Each is its own request, made at the same time as the others, so this is a few small
     * answers in parallel rather than one large one. The rest go back as a "more" of their own.
     */
    private static final int AT_ONCE = 10;

    /** How many replies to ask for under each of them; Reddit says "more" for the rest. */
    private static final String UNDER_EACH = "50";

    /**
     * Its own client, because the comments are fetched at the same time and one chain cannot carry
     * several requests at once. Nothing inside this interceptor rewrites a reply to a thread, so
     * nothing is lost by leaving the chain: everything that reads comments sits outside it and
     * reads what is handed back.
     */
    private static final class ThreadClient {
        static final OkHttpClient INSTANCE = new OkHttpClient.Builder()
                .connectTimeout(10, TimeUnit.SECONDS)
                .readTimeout(15, TimeUnit.SECONDS)
                .build();
    }

    private static final ExecutorService fetching = Executors.newFixedThreadPool(AT_ONCE, job -> {
        Thread thread = new Thread(job, "sync-up-more-comments");
        thread.setDaemon(true);
        return thread;
    });

    /**
     * What Sync asks of Reddit beside the comments themselves, and what has to be asked for
     * here as well.
     *
     * <p>{@code profile_img=true} is what puts each author's picture into the answer, under
     * {@code profile_img} on the comment itself, and Sync's parser stores it from there and
     * from nowhere else — a comment that arrives without it is drawn with no picture beside
     * the name, for good, since nothing goes back for it afterwards. Sync asks for it on the
     * thread and on the endpoint this stands in for, which is why the comments that came with
     * the thread had their pictures and the ones behind a <i>view more</i> did not.
     *
     * <p>{@code always_show_media=1} is asked beside it everywhere Sync asks for comments, so
     * it is asked here too: what this hands back should differ from what Reddit would have
     * answered in as little as possible.
     */
    private static final String SHOW_MEDIA = "always_show_media";

    private static final String AUTHOR_PICTURES = "profile_img";

    // Read the same injected flag as the normal interceptor, without a second patch option.
    public static boolean enabled() { return Inclusion.VALUE; }

    private static final class Inclusion {
        static final boolean VALUE = new FixMoreCommentsPatch().isPatchIncluded();
    }

    @Override
    public boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    @NonNull
    @Override
    protected Response doIntercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        HttpUrl url = request.url();

        if (!HOST.equals(url.host()) || !PATH.equals(url.encodedPath())) {
            return chain.proceed(request);
        }

        String link = idOf(asked(request, "link_id"));
        List<String> children = named(asked(request, "children"));
        if (link == null || children.isEmpty()) {
            // Nothing to go on, so it is left to fail the way it would have anyway rather than
            // guessed at.
            Logger.printInfo(() -> "A view more named no comments, left alone");
            return chain.proceed(request);
        }

        try {
            long began = System.currentTimeMillis();
            JSONArray things = new JSONArray();
            Set<String> delivered = new HashSet<>();
            Response last = null;

            if (children.size() == 1) {
                // One comment, and everything that hangs from it, in one answer.
                Response only = chain.proceed(comment(request, link, children.get(0), MOST_COMMENTS));
                if (!only.isSuccessful() || only.body() == null) {
                    Logger.printInfo(() -> "Could not read a view more: HTTP " + only.code());
                    return only;
                }
                String body = only.body().string();
                only.close();
                last = only;
                JSONArray page = commentsIn(body);
                if (page == null) return gone(request);
                gather(page, new HashSet<>(children), false, things, delivered);
            } else {
                List<String> now = children.subList(0, Math.min(AT_ONCE, children.size()));
                String[] bodies = fetchEach(request, link, now);
                long tookAll = System.currentTimeMillis() - began;

                // What could not be read goes back first with the rest, in the order it was
                // asked, to be asked for again next time rather than lost.
                List<String> left = new ArrayList<>();
                String parent = null;
                int read = 0;
                for (int i = 0; i < now.size(); i++) {
                    String body = bodies[i];
                    if (body == null) {
                        left.add(now.get(i));
                        continue;
                    }
                    String wanted = now.get(i);
                    try {
                        JSONArray page = commentsIn(body);
                        String candidate = parentOf(page, wanted);
                        if (candidate == null) {
                            left.add(wanted);
                            continue;
                        }
                        Set<String> one = new HashSet<>();
                        one.add(wanted);
                        gather(page, one, false, things, delivered);
                        if (parent == null) parent = candidate;
                        read++;
                    } catch (JSONException malformed) {
                        // Do not lose successful siblings because one page was malformed.
                        left.add(wanted);
                    }
                }
                if (read == 0) {
                    Logger.printInfo(() -> "Could not read any of a view more");
                    return gone(request);
                }
                left.addAll(children.subList(now.size(), children.size()));
                // Overlapping subtrees can contain IDs that were also requested separately.
                left.removeAll(delivered);
                if (!left.isEmpty() && parent != null) {
                    things.put(more(left, parent));
                }
                int got = read;
                int remaining = left.size();
                Logger.printDebug(() -> "A view more: fetched " + got + " of " + now.size()
                        + " at once in " + tookAll + "ms, " + remaining + " left for later");
            }

            int found = things.length();
            Logger.printDebug(() -> "A view more asked for " + children.size()
                    + " comments under " + link + "; answered with " + found);
            return respond(request, last, envelope(reconcileContinuations(things, delivered)));
        } catch (JSONException ex) {
            Logger.printInfo(() -> "Could not read the comments behind a view more", ex);
            return gone(request);
        }
    }

    /**
     * What was sent with the request. Sync sends these as a form in the body rather than in the
     * address, and the body is bytes by the time it reaches here because the copy of Volley it
     * carries builds one from the parameters itself.
     *
     * <p>The body is read out of the object rather than written to a sink, because writing one
     * needs okio and Sync keeps okio under another name: asking for {@code okio.Buffer} by name
     * throws {@link NoClassDefFoundError} on a device and takes the app down with it. What
     * {@code RequestBody.create} returns holds the bytes it was given in a field of its own, and
     * a field is found here by its type, since the names do not survive the app being built.
     */
    @Nullable
    /**
     * @return What a request carries under this name, whether in the address or in the form it
     *         sent.
     *
     *         <p>Public because more than one patch needs it: anything answering
     *         `/api/morechildren` has to read what was asked for, and the body can only be
     *         reached by the field's type — okio is in the app under another name, so naming it
     *         throws `NoClassDefFoundError` the first time it is reached.
     */
    public static String asked(Request request, String name) {
        String inAddress = request.url().queryParameter(name);
        if (inAddress != null && !inAddress.isEmpty()) {
            return inAddress;
        }

        byte[] sent = bytesOf(request.body());
        if (sent == null) {
            return null;
        }
        return RequestForms.param(new String(sent, StandardCharsets.UTF_8), name);
    }

    /**
     * @return The bytes the body was built from, or null where they are not held in one field
     *         that can be reached.
     */
    @Nullable
    private static byte[] bytesOf(@Nullable RequestBody body) {
        if (body == null) {
            return null;
        }

        try {
            for (Class<?> held = body.getClass(); held != null; held = held.getSuperclass()) {
                for (Field field : held.getDeclaredFields()) {
                    if (field.getType() != byte[].class) {
                        continue;
                    }
                    field.setAccessible(true);
                    Object value = field.get(body);
                    if (value instanceof byte[]) {
                        return (byte[]) value;
                    }
                }
            }
        } catch (Throwable ex) {
            Logger.printInfo(() -> "Could not read what a view more asked for: " + ex);
        }
        return null;
    }

    /** Drops the kind from a fullname, which the thread is named without. */
    @Nullable
    private static String idOf(@Nullable String fullname) {
        if (fullname == null || fullname.isEmpty()) {
            return null;
        }
        int underscore = fullname.indexOf('_');
        String id = underscore < 0 ? fullname : fullname.substring(underscore + 1);
        return id.isEmpty() ? null : id;
    }

    private static List<String> named(@Nullable String children) {
        List<String> ids = new ArrayList<>();
        if (children == null || children.isEmpty()) {
            return ids;
        }
        Set<String> seen = new HashSet<>();
        for (String id : children.split(",")) {
            String trimmed = id.trim();
            if (!trimmed.isEmpty() && seen.add(trimmed)) {
                ids.add(trimmed);
            }
        }
        return ids;
    }

    /** A comment and everything hanging from it, without the ancestors above it. */
    private static Request comment(Request request, String link, String id, String limit) {
        return request.newBuilder()
                .get()
                .removeHeader("Content-Length")
                .removeHeader("Content-Type")
                .removeHeader("Transfer-Encoding")
                .removeHeader("If-None-Match")
                .removeHeader("If-Modified-Since")
                .url(new HttpUrl.Builder()
                        .scheme("https").host(HOST)
                        .addPathSegment("comments").addPathSegment(link)
                        .addPathSegment("_").addPathSegment(id + ".json")
                        .addQueryParameter("limit", limit)
                        .addQueryParameter("context", "0")
                        .addQueryParameter(SHOW_MEDIA, "1")
                        .addQueryParameter(AUTHOR_PICTURES, "true")
                        .build())
                .build();
    }

    /**
     * Fetches each of these comments, with what hangs from it, all at the same time.
     *
     * @return The answer for each, in the order asked, or null for one that could not be read.
     */
    private static String[] fetchEach(Request request, String link, List<String> ids) {
        String[] bodies = new String[ids.size()];
        List<Call> calls = new ArrayList<>();
        List<Future<String>> running = new ArrayList<>();
        long deadline = System.nanoTime() + TimeUnit.SECONDS.toNanos(30);
        try {
            for (String id : ids) {
                Call call = ThreadClient.INSTANCE.newCall(comment(request, link, id, UNDER_EACH));
                calls.add(call);
                running.add(fetching.submit(() -> {
                    try (Response answered = call.execute()) {
                        if (answered.isSuccessful() && answered.body() != null) {
                            return answered.body().string();
                        }
                        Logger.printInfo(() -> "Comment lookup HTTP " + answered.code());
                        return null;
                    }
                }));
            }
            // Only this thread publishes results. A late call cannot change the returned batch.
            for (int i = 0; i < running.size(); i++) {
                Future<String> task = running.get(i);
                try {
                    long remaining = Math.max(0L, deadline - System.nanoTime());
                    bodies[i] = task.get(remaining, TimeUnit.NANOSECONDS);
                } catch (java.util.concurrent.TimeoutException timeout) {
                    calls.get(i).cancel();
                    task.cancel(true);
                } catch (java.util.concurrent.ExecutionException failed) {
                    Logger.printInfo(() -> "Comment lookup failed: " + failed.getCause().getClass().getSimpleName());
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } finally {
            for (int i = 0; i < running.size(); i++) {
                if (!running.get(i).isDone()) {
                    calls.get(i).cancel();
                    running.get(i).cancel(true);
                }
            }
        }
        return bodies;
    }

    /** @return What the comment that was fetched hangs from, as Reddit names it, or null. */
    @Nullable
    private static String parentOf(JSONArray page, String wanted) {
        if (page == null) return null;
        for (int i = 0; i < page.length(); i++) {
            JSONObject node = page.optJSONObject(i);
            if (node == null || !"t1".equals(node.optString("kind"))) continue;
            JSONObject data = node.optJSONObject("data");
            if (data == null) continue;
            if (wanted.equals(data.optString("id"))) {
                String parent = data.optString("parent_id", "");
                return parent.isEmpty() ? null : parent;
            }
            String found = parentOf(repliesOf(data), wanted);
            if (found != null) return found;
        }
        return null;
    }

    /**
     * A "more" naming the comments not fetched this time, which Sync draws as another "load more"
     * and asks for in turn. Shaped as Reddit shapes one: Sync keeps the ids it lists and stores
     * the row as {@code more_} and the id, so the id is the first of them as Reddit's is, which
     * also keeps it apart from the "more" this one replaces.
     */
    private static JSONObject more(List<String> left, String parent) throws JSONException {
        JSONObject data = new JSONObject();
        data.put("count", left.size());
        data.put("name", "t1_" + left.get(0));
        data.put("id", left.get(0));
        data.put("parent_id", parent);
        data.put("children", new JSONArray(left));

        JSONObject more = new JSONObject();
        more.put("kind", "more");
        more.put("data", data);
        return more;
    }

    /** A thread is two listings, the post first and its comments second. */
    @Nullable
    private static JSONArray commentsIn(String body) throws JSONException {
        JSONArray listings = new JSONArray(body);
        if (listings.length() < 2) {
            return null;
        }
        JSONObject comments = listings.optJSONObject(1);
        JSONObject data = comments == null ? null : comments.optJSONObject("data");
        return data == null ? null : data.optJSONArray("children");
    }

    /**
     * Flattens what was asked for, and everything hanging from it, into the list the old
     * endpoint answered with. A comment is taken once its own id was named or once something
     * above it was, which is how the replies to a named comment come along with it.
     */
    private static void gather(@Nullable JSONArray children, Set<String> wanted, boolean inside,
                               JSONArray things, Set<String> delivered) throws JSONException {
        if (children == null) {
            return;
        }

        for (int i = 0; i < children.length(); i++) {
            JSONObject node = children.optJSONObject(i);
            JSONObject data = node == null ? null : node.optJSONObject("data");
            if (data == null) {
                continue;
            }

            String kind = node.optString("kind", "");
            boolean take = inside || wanted.contains(data.optString("id", ""));

            if ("more".equals(kind)) {
                // Kept so that what is left behind this one can be asked for in turn.
                if (take) {
                    things.put(node);
                }
                continue;
            }
            if (!"t1".equals(kind)) {
                continue;
            }

            // Read before the replies are cleared, since the tree is walked from them.
            JSONArray replies = repliesOf(data);
            String id = data.optString("id", "");
            if (take && !id.isEmpty() && delivered.add(id)) {
                // Flattened: every thing names its parent, and Sync builds the tree from that.
                // Leaving the replies nested as well would have each of them put in twice.
                data.put("replies", "");
                things.put(node);
            }
            gather(replies, wanted, take, things, delivered);
        }
    }

    @Nullable
    private static JSONArray repliesOf(JSONObject comment) {
        Object replies = comment.opt("replies");
        if (!(replies instanceof JSONObject)) {
            // Reddit writes an empty string where a comment has none.
            return null;
        }
        JSONObject data = ((JSONObject) replies).optJSONObject("data");
        return data == null ? null : data.optJSONArray("children");
    }

    // Overlapping focused pages can include a continuation for a comment
    // delivered on another page. Preserve each parent and the first row position.
    private static JSONArray reconcileContinuations(JSONArray things, Set<String> delivered)
            throws JSONException {
        JSONArray result = new JSONArray();
        java.util.Map<String, Set<String>> byParent = new java.util.HashMap<>();
        for (int i = 0; i < things.length(); i++) {
            JSONObject node = things.getJSONObject(i);
            JSONObject data = node.optJSONObject("data");
            JSONArray ids = data == null ? null : data.optJSONArray("children");
            String parent = data == null ? "" : data.optString("parent_id", "");
            if (!"more".equals(node.optString("kind")) || ids == null || ids.length() == 0
                    || parent.isEmpty()) {
                result.put(node);
                continue;
            }
            Set<String> seen = byParent.computeIfAbsent(parent, key -> new HashSet<>());
            List<String> left = new ArrayList<>();
            for (int j = 0; j < ids.length(); j++) {
                String id = ids.optString(j, "");
                if (!id.isEmpty() && !delivered.contains(id) && seen.add(id)) left.add(id);
            }
            if (left.size() == ids.length()) result.put(node);
            else if (!left.isEmpty()) result.put(more(left, parent));
        }
        return result;
    }

    /** The shape the old endpoint answered in. */
    private static JSONObject envelope(JSONArray things) throws JSONException {
        JSONObject data = new JSONObject();
        data.put("things", things);

        JSONObject json = new JSONObject();
        json.put("errors", new JSONArray());
        json.put("data", data);

        JSONObject root = new JSONObject();
        root.put("json", json);
        return root;
    }

    private static Response respond(Request request, @Nullable Response answered, JSONObject body) {
        Response.Builder built = answered != null
                ? answered.newBuilder()
                : new Response.Builder().protocol(Protocol.HTTP_1_1);

        return built
                .message("OK")
                .code(HttpURLConnection.HTTP_OK)
                .request(request)
                .removeHeader("Content-Length")
                .removeHeader("Content-Encoding")
                .removeHeader("ETag")
                .removeHeader("Last-Modified")
                .header("Content-Type", "application/json")
                .body(ResponseBody.create(body.toString(), MediaType.get("application/json")))
                .build();
    }

    private static Response gone(Request request) {
        return new Response.Builder()
                .message("Gone")
                .code(HttpURLConnection.HTTP_GONE)
                .protocol(Protocol.HTTP_1_1)
                .request(request)
                .header("Content-Type", "application/json")
                .body(ResponseBody.create("{}", MediaType.get("application/json")))
                .build();
    }
}
