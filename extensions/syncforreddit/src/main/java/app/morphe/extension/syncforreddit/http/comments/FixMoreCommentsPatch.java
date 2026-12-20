/*
 * Comment recovery: Sync Up; completion-order lookup adapted from TheLastWallaby/revanced-redditsync,
 * and placement indexing/continuation ordering from wchill/patcheddit.
 * See CREDITS.md and notices/ for source attribution and license terms.
 */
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
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Map;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ExecutorCompletionService;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.atomic.AtomicLong;
import app.morphe.extension.syncforreddit.ui.sort.CommentSorts;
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

    private static final int WORKERS = 6;
    private static final long SOFT_LIMIT = TimeUnit.SECONDS.toNanos(5);
    private static final long HARD_LIMIT = TimeUnit.SECONDS.toNanos(30);
    private static final long PEEK_LIMIT = 4L * 1024 * 1024;
    private static final int MAX_PLACEMENTS = 10_000;
    private static final java.util.regex.Pattern REDDIT_ID =
            java.util.regex.Pattern.compile("[a-zA-Z0-9]{1,64}");
    private static final AtomicLong retryUntilNanos = new AtomicLong();
    private static final ExecutorService fetching = new ThreadPoolExecutor(
            WORKERS, WORKERS, 0L, TimeUnit.SECONDS, new ArrayBlockingQueue<>(24), job -> {
        Thread thread = new Thread(job, "sync-up-more-comments");
        thread.setDaemon(true);
        return thread;
    });

    // Adapted from Patcheddit's placement cache. Only IDs, parent IDs and depths are
    // retained, not the contents of comments or account credentials.
    private static final Map<String, Placement> placements = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Placement> eldest) {
            return size() > MAX_PLACEMENTS;
        }
    };

    private static final Map<String, String> commentPosts = new LinkedHashMap<>(16, 0.75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, String> eldest) {
            return size() > MAX_PLACEMENTS;
        }
    };

    private static final class Placement {
        final String parent;
        final int depth;
        Placement(String parent, int depth) {
            this.parent = parent;
            this.depth = depth;
        }
    }

    private static final class Page {
        final JSONArray nodes;
        Page(JSONArray nodes) { this.nodes = nodes; }
    }

    private static final class Attempt {
        final Page page;
        final int status;
        final boolean tryAlternate;
        Attempt(Page page, int status, boolean tryAlternate) {
            this.page = page;
            this.status = status;
            this.tryAlternate = tryAlternate;
        }
    }

    private interface Caller {
        Response fetch(Request request) throws IOException;
    }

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
            Response response = chain.proceed(request);
            if (!nativePlacementHook() && HOST.equals(url.host())
                    && url.encodedPath().contains("/comments/")) {
                rememberThread(response);
            }
            return response;
        }

        String link = idOf(asked(request, "link_id"));
        List<String> children = named(asked(request, "children"));
        if (link == null || !validId(link) || children.isEmpty()) {
            return chain.proceed(request);
        }
        if (coolingDown()) return unavailable(request, 429);

        try {
            long began = System.nanoTime();
            JSONArray things = new JSONArray();
            Set<String> delivered = new HashSet<>();
            List<String> now = children.subList(0, Math.min(AT_ONCE, children.size()));
            Page[] pages;
            if (now.size() == 1) {
                Attempt result = lookup(chain::proceed, chain.call(), request,
                        link, now.get(0), MOST_COMMENTS);
                if (result.page == null) return unavailable(request, result.status);
                pages = new Page[]{result.page};
            } else {
                pages = fetchEach(chain.call(), request, link, now);
            }
            if (chain.call().isCanceled() || Thread.currentThread().isInterrupted()) {
                throw new IOException("Comment expansion canceled");
            }

            // Consume only validated pages, in the originally requested order.
            for (int i = 0; i < now.size(); i++) {
                Page page = pages[i];
                if (page == null) continue;
                Set<String> wanted = new HashSet<>();
                wanted.add(now.get(i));
                gather(page.nodes, wanted, false, things, delivered);
            }
            if (delivered.isEmpty()) return unavailable(request, 503);

            // Use known placement from Reddit, NOT the first successful sibling's parent.
            // On a cache miss, preserve the original expansion instead of losing a child
            // or attaching it to an unrelated branch.
            Map<String, List<String>> remaining = new LinkedHashMap<>();
            Map<String, Integer> depths = new LinkedHashMap<>();
            String explicitParent = asked(request, "parent_id");
            for (String id : children) {
                if (delivered.contains(id)) continue;
                Placement placement;
                synchronized (placements) {
                    placement = placements.get(placementKey(link, id));
                }
                if (placement == null && validParent(link, explicitParent)) {
                    placement = new Placement(explicitParent, -1);
                }
                if (placement == null) {
                    Logger.printDebug(() -> "View more placement was not available; retaining expansion");
                    return unavailable(request, 503);
                }
                remaining.computeIfAbsent(placement.parent, ignored -> new ArrayList<>()).add(id);
                if (placement.depth >= 0) depths.putIfAbsent(placement.parent, placement.depth);
            }
            for (Map.Entry<String, List<String>> entry : remaining.entrySet()) {
                JSONObject continuation = more(entry.getValue(), entry.getKey());
                Integer depth = depths.get(entry.getKey());
                if (depth != null) continuation.getJSONObject("data").put("depth", depth);
                things.put(continuation);
            }

            JSONArray reconciled = reconcileContinuations(things, delivered);
            JSONArray ordered = orderThings(reconciled, new HashSet<>(children), delivered);
            int found = delivered.size();
            long elapsed = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - began);
            Logger.printDebug(() -> "A view more delivered " + found + " comments in " + elapsed + "ms");
            return respond(request, null, envelope(ordered));
        } catch (JSONException ex) {
            Logger.printInfo(() -> "Could not read the comments behind a view more", ex);
            return unavailable(request, 503);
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
            if (trimmed.startsWith("t1_")) trimmed = trimmed.substring(3);
            if (validId(trimmed) && seen.add(trimmed)) {
                ids.add(trimmed);
            }
        }
        return ids;
    }

    private static boolean validId(String id) {
        return id != null && REDDIT_ID.matcher(id).matches();
    }

    private static boolean validParent(String link, String parent) {
        return parent != null && (parent.equals("t3_" + link)
                || (parent.startsWith("t1_") && validId(parent.substring(3))));
    }

    private static String placementKey(String post, String child) {
        return post + ":" + child;
    }

    /** Set by the patch only when the native parser matches the verified Free APK. */
    public static boolean nativePlacementHook() { return false; }

    /**
     * Called at entry to the native parser. No response is parsed twice, including large
     * comment listings and listings restored from Volley's cache. The kind and JSON are
     * the original arguments; only immutable identifiers are retained.
     */
    public static void rememberNative(int kind, JSONObject data) {
        if (data == null || (kind != 1 && kind != 9)) return;
        try {
            String post = data.optString("link_id", "");
            post = post.startsWith("t3_") ? post.substring(3) : null;
            String parent = data.optString("parent_id", "");
            if (!validId(post)) {
                if (parent.startsWith("t3_")) post = parent.substring(3);
                else if (parent.startsWith("t1_")) {
                    synchronized (placements) { post = commentPosts.get(parent.substring(3)); }
                }
            }
            if (validId(post)) rememberNode(post, kind == 9 ? "more" : "t1", data);
        } catch (RuntimeException ignored) {
            // Indexing must never prevent the original parser from running.
        }
    }

    private static void rememberNode(String post, String kind, JSONObject data) {
        String parent = data.optString("parent_id");
        if (!validParent(post, parent)) return;
        Placement placement = new Placement(parent, data.optInt("depth", -1));
        synchronized (placements) {
            if ("more".equals(kind)) {
                JSONArray ids = data.optJSONArray("children");
                if (ids != null) for (int j = 0; j < ids.length(); j++) {
                    String id = ids.optString(j);
                    if (id.startsWith("t1_")) id = id.substring(3);
                    if (validId(id)) placements.put(placementKey(post, id), placement);
                }
            } else if ("t1".equals(kind)) {
                String id = data.optString("id");
                if (validId(id)) {
                    commentPosts.put(id, post);
                    placements.put(placementKey(post, id), placement);
                }
            }
        }
    }

    /** Record known placement before gather clears replies. */
    private static void rememberPage(String post, JSONArray nodes, int depth) {
        if (nodes == null || depth > 128) return;
        for (int i = 0; i < nodes.length(); i++) {
            JSONObject node = nodes.optJSONObject(i);
            JSONObject data = node == null ? null : node.optJSONObject("data");
            if (data == null) continue;
            String kind = node.optString("kind");
            rememberNode(post, kind, data);
            if ("t1".equals(kind)) rememberPage(post, repliesOf(data), depth + 1);
        }
    }

    /** Non-destructive and bounded: a failed/truncated peek never consumes the real reply. */
    private static void rememberThread(Response response) {
        if (!response.isSuccessful() || response.body() == null ||
                response.body().contentLength() > PEEK_LIMIT) return;
        try (ResponseBody peek = response.peekBody(PEEK_LIMIT + 1)) {
            String text = peek.string();
            JSONArray listings = new JSONArray(text);
            String post = postIn(listings);
            if (post != null) rememberPage(post, commentsIn(listings), 0);
        } catch (Exception ignored) {
            // Optional placement index; leave the original response untouched.
        }
    }

    private static String requestSort(Request request) {
        String sort = CommentSorts.sheetKey(CommentSorts.chosen(asked(request, "sort")));
        if (sort == null) return null;
        switch (sort) {
            case "best": return "confidence";
            case "top": case "new": case "old": case "controversial":
            case "qa": case "random": case "live": return sort;
            default: return null; // Suggested/unknown: let Reddit select the order.
        }
    }

    /** Preserve Sync's headers and parameters, changing only the requested Reddit route. */
    private static Request comment(Request request, String link, String id, String limit,
                                   boolean alternate) {
        HttpUrl.Builder url = new HttpUrl.Builder().scheme("https").host(HOST)
                .addPathSegment("comments");
        if (alternate) {
            url.addPathSegment(link + ".json").addQueryParameter("comment", id)
                    .addQueryParameter("depth", "10");
        } else {
            url.addPathSegment(link).addPathSegment("_").addPathSegment(id + ".json");
        }
        url.addQueryParameter("limit", limit)
                .addQueryParameter("context", "0")
                .addQueryParameter(SHOW_MEDIA, "1")
                .addQueryParameter(AUTHOR_PICTURES, "true");
        String sort = requestSort(request);
        if (sort != null) url.addQueryParameter("sort", sort);
        return request.newBuilder().get()
                .removeHeader("Content-Length")
                .removeHeader("Content-Type")
                .removeHeader("Transfer-Encoding")
                .removeHeader("If-None-Match")
                .removeHeader("If-Modified-Since")
                .url(url.build()).build();
    }

    private static long retryRemainingNanos() {
        long until = retryUntilNanos.get();
        return until == 0L ? 0L : Math.max(0L, until - System.nanoTime());
    }

    private static boolean coolingDown() {
        return retryRemainingNanos() > 0;
    }

    private static void throttle(Response response) {
        if (response.code() != 429) return;
        long seconds = 30;
        String retryAfter = response.header("Retry-After");
        if (retryAfter != null) {
            try {
                seconds = Long.parseLong(retryAfter.trim());
            } catch (NumberFormatException notSeconds) {
                try {
                    java.text.SimpleDateFormat date = new java.text.SimpleDateFormat(
                            "EEE, dd MMM yyyy HH:mm:ss zzz", Locale.US);
                    date.setLenient(false);
                    java.util.Date until = date.parse(retryAfter);
                    if (until != null) seconds = (until.getTime() - System.currentTimeMillis() + 999L) / 1000L;
                } catch (java.text.ParseException ignored) { }
            }
        }
        long delay = TimeUnit.SECONDS.toNanos(Math.max(1, Math.min(86400, seconds)));
        long until = System.nanoTime() + delay;
        // Avoid newer atomic update APIs on older Android versions.
        long previous;
        do {
            previous = retryUntilNanos.get();
            if (previous != 0L && until - previous <= 0L) return;
        } while (!retryUntilNanos.compareAndSet(previous, until));
    }

    private static Attempt attempt(Caller caller, Request request, String link, String id,
                                   String limit, boolean alternate) throws IOException {
        if (coolingDown()) return new Attempt(null, 429, false);
        try (Response response = caller.fetch(comment(request, link, id, limit, alternate))) {
            int status = response.code();
            throttle(response);
            if (!response.isSuccessful() || response.body() == null) {
                return new Attempt(null, status, status == 404);
            }
            try {
                JSONArray listings = new JSONArray(response.body().string());
                if (!link.equals(postIn(listings))) return new Attempt(null, 503, false);
                JSONArray nodes = commentsIn(listings);
                rememberPage(link, nodes, 0);
                String parent = parentOf(nodes, id);
                if (validParent(link, parent)) return new Attempt(new Page(nodes), status, false);
                // A valid thread with no focal ID can be retried once on the alternate route.
                return new Attempt(null, 503, nodes != null);
            } catch (JSONException invalid) {
                return new Attempt(null, 503, false);
            }
        }
    }

    /** Wallaby's alternate focused listing, only after a missing focal ID or HTTP 404. */
    private static Attempt lookup(Caller caller, Call outer, Request request, String link,
                                  String id, String limit) throws IOException {
        Attempt first = attempt(caller, request, link, id, limit, false);
        if (first.page != null || !first.tryAlternate || coolingDown() ||
                outer.isCanceled() || Thread.currentThread().isInterrupted()) return first;
        return attempt(caller, request, link, id, limit, true);
    }

    private static final class Lookup implements Caller {
        private Call current;
        private boolean canceled;
        @Override public Response fetch(Request request) throws IOException {
            Call call;
            synchronized (this) {
                if (canceled) throw new IOException("Comment lookup canceled");
                call = ThreadClient.INSTANCE.newCall(request);
                current = call;
            }
            return call.execute();
        }
        synchronized void cancel() {
            canceled = true;
            if (current != null) current.cancel();
        }
    }

    private static final class IndexedPage {
        final int index;
        final Page page;
        IndexedPage(int index, Page page) { this.index = index; this.page = page; }
    }

    /** Completion-order waiting (Wallaby), request-order delivery (Sync Up). */
    private static Page[] fetchEach(Call outer, Request request, String link, List<String> ids)
            throws IOException {
        Page[] pages = new Page[ids.size()];
        ExecutorCompletionService<IndexedPage> completed = new ExecutorCompletionService<>(fetching);
        List<Future<IndexedPage>> running = new ArrayList<>();
        List<Lookup> lookups = new ArrayList<>();
        long start = System.nanoTime();
        boolean gotPage = false;
        try {
            for (int i = 0; i < ids.size() && !coolingDown() && !outer.isCanceled(); i++) {
                final int index = i;
                Lookup task = new Lookup();
                try {
                    Future<IndexedPage> future = completed.submit(() ->
                            new IndexedPage(index, lookup(task, outer, request, link,
                                    ids.get(index), UNDER_EACH).page));
                    running.add(future);
                    lookups.add(task);
                } catch (RejectedExecutionException busy) {
                    // A different expansion occupies the bounded queue; keep the remaining IDs.
                    break;
                }
            }
            int outstanding = running.size();
            while (outstanding > 0 && !outer.isCanceled()) {
                Future<IndexedPage> done = completed.poll();
                if (done == null) {
                    long deadline = start + (gotPage ? SOFT_LIMIT : HARD_LIMIT);
                    long remaining = deadline - System.nanoTime();
                    if (remaining <= 0 || coolingDown()) break;
                    done = completed.poll(Math.min(remaining, TimeUnit.MILLISECONDS.toNanos(100)),
                            TimeUnit.NANOSECONDS);
                    if (done == null) continue;
                }
                outstanding--;
                try {
                    IndexedPage page = done.get();
                    pages[page.index] = page.page;
                    gotPage |= page.page != null;
                } catch (java.util.concurrent.ExecutionException failed) {
                    Logger.printDebug(() -> "Comment lookup failed: " + failed.getCause().getClass().getSimpleName());
                }
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new IOException("Comment expansion interrupted", interrupted);
        } finally {
            for (int i = 0; i < running.size(); i++) {
                if (!running.get(i).isDone()) {
                    lookups.get(i).cancel();
                    running.get(i).cancel(true);
                }
            }
        }
        if (outer.isCanceled()) throw new IOException("Comment expansion canceled");
        return pages;
    }

    /** @return What the comment that was fetched hangs from, as Reddit names it, or null. */
    @Nullable
    private static String parentOf(JSONArray page, String wanted) {
        return parentOf(page, wanted, 0);
    }

    private static String parentOf(JSONArray page, String wanted, int depth) {
        if (page == null || depth > 64) return null;
        for (int i = 0; i < page.length(); i++) {
            JSONObject node = page.optJSONObject(i);
            if (node == null || !"t1".equals(node.optString("kind"))) continue;
            JSONObject data = node.optJSONObject("data");
            if (data == null) continue;
            if (wanted.equals(data.optString("id"))) {
                String parent = data.optString("parent_id", "");
                return parent.isEmpty() ? null : parent;
            }
            String found = parentOf(repliesOf(data), wanted, depth + 1);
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
    private static JSONArray commentsIn(JSONArray listings) {
        if (listings.length() < 2) return null;
        JSONObject comments = listings.optJSONObject(1);
        JSONObject data = comments == null ? null : comments.optJSONObject("data");
        return data == null ? null : data.optJSONArray("children");
    }

    @Nullable
    private static String postIn(JSONArray listings) {
        JSONObject listing = listings.optJSONObject(0);
        JSONObject data = listing == null ? null : listing.optJSONObject("data");
        JSONArray children = data == null ? null : data.optJSONArray("children");
        JSONObject post = children == null || children.length() != 1 ? null : children.optJSONObject(0);
        if (post == null || !"t3".equals(post.optString("kind"))) return null;
        JSONObject postData = post.optJSONObject("data");
        String id = postData == null ? null : postData.optString("id");
        return validId(id) ? id : null;
    }

    /**
     * Flattens what was asked for, and everything hanging from it, into the list the old
     * endpoint answered with. A comment is taken once its own id was named or once something
     * above it was, which is how the replies to a named comment come along with it.
     */
    private static void gather(@Nullable JSONArray children, Set<String> wanted, boolean inside,
                               JSONArray things, Set<String> delivered) throws JSONException {
        gather(children, wanted, inside, things, delivered, 0);
    }

    private static void gather(@Nullable JSONArray children, Set<String> wanted, boolean inside,
                               JSONArray things, Set<String> delivered, int depth) throws JSONException {
        if (depth > 128) throw new JSONException("Comment tree too deep");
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
            gather(replies, wanted, take, things, delivered, depth + 1);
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

    // Combine paged placeholders per verified parent, keeping the first row position.
    // Empty placeholders (continue thread links) retain their native representation.
    private static JSONArray reconcileContinuations(JSONArray things, Set<String> delivered)
            throws JSONException {
        JSONArray result = new JSONArray();
        Map<String, JSONObject> first = new LinkedHashMap<>();
        Map<String, Set<String>> pending = new LinkedHashMap<>();
        List<JSONObject> ordered = new ArrayList<>();
        for (int i = 0; i < things.length(); i++) {
            JSONObject node = things.getJSONObject(i);
            JSONObject data = node.optJSONObject("data");
            JSONArray ids = data == null ? null : data.optJSONArray("children");
            String parent = data == null ? "" : data.optString("parent_id", "");
            if (!"more".equals(node.optString("kind")) || ids == null || ids.length() == 0
                    || parent.isEmpty()) {
                ordered.add(node);
                continue;
            }
            JSONObject prior = first.get(parent);
            if (prior == null) {
                first.put(parent, node);
                ordered.add(node);
            } else {
                JSONObject priorData = prior.getJSONObject("data");
                priorData.put("count", Math.max(priorData.optInt("count"), data.optInt("count")));
                if (!priorData.has("depth") && data.has("depth")) priorData.put("depth", data.getInt("depth"));
            }
            Set<String> left = pending.computeIfAbsent(parent, key -> new LinkedHashSet<>());
            for (int j = 0; j < ids.length(); j++) {
                String id = ids.optString(j, "");
                if (validId(id) && !delivered.contains(id)) left.add(id);
            }
        }
        for (JSONObject node : ordered) {
            JSONObject data = node.optJSONObject("data");
            String parent = data == null ? "" : data.optString("parent_id", "");
            if (first.get(parent) == node) {
                Set<String> ids = pending.get(parent);
                if (ids.isEmpty()) continue;
                String id = ids.iterator().next();
                data.put("id", id);
                data.put("name", "t1_" + id);
                data.put("children", new JSONArray(ids));
                data.put("count", Math.max(data.optInt("count"), ids.size()));
            }
            result.put(node);
        }
        return result;
    }

    // Some Sync paths walk the flat response in order. Preserve sibling order and
    // emit each parent before its descendants, refusing an orphan or a cycle.
    private static JSONArray orderThings(JSONArray things, Set<String> requested,
                                         Set<String> delivered) throws JSONException {
        List<JSONObject> roots = new ArrayList<>();
        Map<String, List<JSONObject>> replies = new LinkedHashMap<>();
        int comments = 0;
        for (int i = 0; i < things.length(); i++) {
            JSONObject node = things.getJSONObject(i);
            JSONObject data = node.getJSONObject("data");
            String parent = data.optString("parent_id", "");
            String parentId = parent.startsWith("t1_") ? parent.substring(3) : null;
            if (parentId != null && requested.contains(parentId) && !delivered.contains(parentId)) {
                throw new JSONException("Unresolved requested parent");
            }
            List<JSONObject> siblings = parentId != null && delivered.contains(parentId)
                    ? replies.computeIfAbsent(parentId, key -> new ArrayList<>()) : roots;
            siblings.add(node);
            if ("t1".equals(node.optString("kind"))) comments++;
        }
        JSONArray ordered = new JSONArray();
        ArrayDeque<Iterator<JSONObject>> stack = new ArrayDeque<>();
        stack.push(roots.iterator());
        while (!stack.isEmpty()) {
            Iterator<JSONObject> branch = stack.peek();
            if (!branch.hasNext()) {
                stack.pop();
                continue;
            }
            JSONObject node = branch.next();
            ordered.put(node);
            if ("t1".equals(node.optString("kind"))) {
                comments--;
                List<JSONObject> children = replies.get(node.getJSONObject("data").optString("id"));
                if (children != null) stack.push(children.iterator());
            }
        }
        if (comments != 0) throw new JSONException("Invalid comment parent graph");
        return ordered;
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

    /** Return a retryable failure instead of a false empty success or a permanent Gone. */
    private static Response unavailable(Request request, int code) {
        int status = coolingDown() || code == 429 ? 429 :
                (code == 401 || code == 403 ? code : 503);
        Response.Builder builder = new Response.Builder()
                .message(status == 429 ? "Too Many Requests" : "Comment expansion unavailable")
                .code(status)
                .protocol(Protocol.HTTP_1_1)
                .request(request)
                .header("Content-Type", "application/json");
        if (status == 429) {
            long remaining = retryRemainingNanos();
            builder.header("Retry-After", String.valueOf(Math.max(1, (remaining + 999999999L) / 1000000000L)));
        }
        return builder.body(ResponseBody.create("{}", MediaType.get("application/json"))).build();
    }
}
