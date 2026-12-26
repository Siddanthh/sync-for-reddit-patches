package app.morphe.extension.syncforreddit.ui.missing;

import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.widget.TextView;

import java.lang.ref.WeakReference;
import java.lang.reflect.Field;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import app.mix.extension.syncforreddit.media.providers.RedgifsLookup;
import app.mix.extension.syncforreddit.media.providers.ImgurMedia;
import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;

/** Explain a native error only when reliable evidence is available. */
public final class MissingMedia {
    private MissingMedia() {}

    public static boolean isPatchIncluded() { return false; }

    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final WeakHashMap<Object, State> SCREENS = new WeakHashMap<>();
    private static final Object LOCK = new Object();
    private static final Map<String, Result> RESULTS = new LinkedHashMap<String, Result>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Result> eldest) {
            return size() > 200;
        }
    };
    private static final Map<String, List<Delivery>> PENDING = new LinkedHashMap<>();
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(2, 2, 30,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(8), task -> {
                Thread thread = new Thread(task, "sync-missing-media");
                thread.setDaemon(true);
                return thread;
            });

    private static final class Client {
        static final OkHttpClient INSTANCE = new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false).retryOnConnectionFailure(false)
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(6, TimeUnit.SECONDS).build();
    }

    private static final class State {
        String load;
        long generation;
    }
    private static final class Result {
        final String words;
        final long expiry = SystemClock.elapsedRealtime() + 120_000;
        Result(String words) { this.words = words; }
    }
    private static final class Target {
        final String kind, key, address;
        Target(String kind, String key, String address) {
            this.kind = kind; this.key = kind + ":" + key; this.address = address;
        }
    }

    /** Invalidate a previous error as soon as another native load starts. */
    public static void loading(Object screen, String url) {
        if (!isPatchIncluded() || Looper.myLooper() != Looper.getMainLooper()) return;
        State state = state(screen);
        state.generation++;
        state.load = null;
        try {
            Target target = target(url);
            state.load = target == null ? null : target.key;
        } catch (RuntimeException ignored) { }
    }

    private static State state(Object screen) {
        State state = SCREENS.get(screen);
        if (state == null) { state = new State(); SCREENS.put(screen, state); }
        return state;
    }

    public static void failed(Object screen, String url, int code) {
        if (!isPatchIncluded() || Looper.myLooper() != Looper.getMainLooper()) return;
        try {
            State state = state(screen);
            long generation = ++state.generation;
            if (code == 24 || code == 26 || code == 27) return; // SSL, timeout, unknown host.
            Target target = target(url);
            if (target == null || (state.load != null && !state.load.equals(target.key))) return;
            WeakReference<Object> ref = new WeakReference<>(screen);
            // Native code still needs to write its message; capture it after the method returns.
            MAIN.post(() -> {
                Object current = ref.get();
                if (current == null || state(current).generation != generation) return;
                TextView view = message(current);
                if (view == null || !view.isShown() || !view.isAttachedToWindow()) return;
                Delivery delivery = new Delivery(ref, view, generation);
                request(target, delivery);
            });
        } catch (RuntimeException ignored) { }
    }

    private static final class Delivery {
        final WeakReference<Object> screen;
        final WeakReference<TextView> view;
        final String original;
        final long generation;
        Delivery(WeakReference<Object> screen, TextView view, long generation) {
            this.screen = screen; this.view = new WeakReference<>(view);
            this.original = view.getText().toString(); this.generation = generation;
        }
        void say(String words) {
            if (words == null) return;
            Object owner = screen.get();
            TextView text = view.get();
            if (owner != null && text != null && state(owner).generation == generation
                    && message(owner) == text && text.isAttachedToWindow() && text.isShown()
                    && original.contentEquals(text.getText())) text.setText(words);
        }
    }

    private static TextView message(Object screen) {
        for (Class<?> type = screen.getClass(); type != null; type = type.getSuperclass()) {
            try {
                Field field = type.getDeclaredField("mErrorMessage");
                field.setAccessible(true);
                Object value = field.get(screen);
                return value instanceof TextView ? (TextView) value : null;
            } catch (NoSuchFieldException ignored) { }
            catch (Exception ignored) { return null; }
        }
        return null;
    }

    private static Target target(String raw) {
        HttpUrl url = raw == null ? null : HttpUrl.parse(raw);
        if (url == null || !url.username().isEmpty() || !url.password().isEmpty()
                || url.port() != (url.isHttps() ? 443 : 80)) return null;
        String host = url.host();
        List<String> parts = url.pathSegments();
        String first = parts.get(0);
        if ("i.redd.it".equals(host) && parts.size() == 1
                && first.matches("[A-Za-z0-9]{1,40}[.](?i:jpg|jpeg|png|gif|webp)"))
            return new Target("reddit-image", first, "https://i.redd.it/" + first);
        if ("v.redd.it".equals(host) && first.matches("[A-Za-z0-9]{1,40}"))
            return new Target("reddit-video", first, "https://v.redd.it/" + first + "/DASHPlaylist.mpd");
        if ("i.imgur.com".equals(host) && parts.size() == 1
                && first.matches("[A-Za-z0-9]{5,8}[.](?i:jpg|jpeg|png|gif|webp|mp4|gifv|webm)")) {
            String file = first.replaceFirst("(?i)[.]gifv$", ".mp4");
            return new Target("imgur", file, "https://i.imgur.com/" + file);
        }
        if (("imgur.com".equals(host) || "m.imgur.com".equals(host)) && parts.size() == 1
                && first.matches("[A-Za-z0-9]{5,8}"))
            return new Target("imgur", first + ".jpg", "https://i.imgur.com/" + first + ".jpg");
        if (host.equals("redgifs.com") || host.endsWith(".redgifs.com")
                || host.equals("gfycat.com") || host.endsWith(".gfycat.com")) {
            String id = parts.get(parts.size() - 1).replaceFirst("(?i)(?:-mobile|-silent)?[.](?:mp4|webm|gif|jpg|jpeg|png)$", "");
            if (id.isEmpty() && parts.size() > 1) id = parts.get(parts.size() - 2);
            if (id.matches("[A-Za-z]{3,100}"))
                return new Target("redgifs", id.toLowerCase(Locale.ROOT), null);
        }
        if (host.equals("streamable.com") || host.equals("www.streamable.com")) {
            String id = parts.size() == 1 ? first : parts.size() == 2 && "e".equals(first) ? parts.get(1) : "";
            if (id.matches("[A-Za-z0-9]{4,10}"))
                return new Target("streamable", id, "https://api.streamable.com/videos/" + id);
        }
        return null;
    }

    /** Reuse the final native API answer rather than requesting another RedGifs token. */
    public static void observeRedgifs(Response response) {
        if (!isPatchIncluded()) return;
        try {
            HttpUrl url = response.request().url();
            List<String> parts = url.pathSegments();
            if (!"api.redgifs.com".equals(url.host()) || parts.size() != 3
                    || !"v2".equals(parts.get(0)) || !"gifs".equals(parts.get(1))
                    || !parts.get(2).matches("[A-Za-z]{3,100}")) return;
            String key = "redgifs:" + parts.get(2).toLowerCase(Locale.ROOT);
            if (!response.isSuccessful() && response.code() != 404 && response.code() != 410) return;
            String words = response.code() == 410 ? "Deleted from RedGifs"
                    : response.code() == 404 ? "Not available on RedGifs" : null;
            synchronized (LOCK) { RESULTS.put(key, new Result(words)); }
        } catch (RuntimeException ignored) { }
    }

    /** Reuse evidence from the selected archive recovery path, not a second archive request. */
    public static void noteUnavailable(String url, boolean imgur, boolean archiveMiss) {
        if (!isPatchIncluded()) return;
        try {
            Target target = target(url);
            if (target == null || !(imgur ? "imgur".equals(target.kind) : "reddit-image".equals(target.kind))) return;
            String words = imgur ? "Not available on Imgur" : "Image not found on Reddit";
            if (archiveMiss) words += "; no archived copy found";
            synchronized (LOCK) { RESULTS.put(target.key, new Result(words)); }
        } catch (RuntimeException ignored) { }
    }

    private static void request(Target target, Delivery delivery) {
        Result cached;
        synchronized (LOCK) {
            cached = RESULTS.get(target.key);
            if (cached != null && cached.expiry <= SystemClock.elapsedRealtime()) {
                RESULTS.remove(target.key); cached = null;
            }
            if (cached == null && target.address != null) {
                List<Delivery> waiting = PENDING.get(target.key);
                if (waiting != null) {
                    if (waiting.size() < 8) waiting.add(delivery);
                    return;
                }
                waiting = new ArrayList<>(); waiting.add(delivery);
                PENDING.put(target.key, waiting);
                try { WORK.execute(() -> lookup(target)); }
                catch (RejectedExecutionException full) { PENDING.remove(target.key); }
                return;
            }
        }
        if (cached != null) delivery.say(cached.words);
        else if ("redgifs".equals(target.kind)) {
            RedgifsLookup known = RedgifsLookup.get(target.key.substring("redgifs:".length()));
            if (known != null) delivery.say(known.status == 410 ? "Deleted from RedGifs"
                    : known.status == 404 ? "Not available on RedGifs" : null);
        }
    }

    private static void lookup(Target target) {
        String words = null;
        try { words = probe(target); } catch (Exception ignored) { }
        List<Delivery> waiting;
        synchronized (LOCK) {
            // A newer observation from the real recovery request wins over a probe.
            Result recent = RESULTS.get(target.key);
            if (recent != null && recent.expiry > SystemClock.elapsedRealtime()) words = recent.words;
            else RESULTS.put(target.key, new Result(words));
            waiting = PENDING.remove(target.key);
        }
        final String result = words;
        if (waiting != null && result != null) MAIN.post(() -> {
            for (Delivery delivery : waiting) delivery.say(result);
        });
    }

    private static String probe(Target target) throws Exception {
        Request request = new Request.Builder().url(target.address).header("Range", "bytes=0-2047").build();
        try (Response response = Client.INSTANCE.newCall(request).execute()) {
            switch (target.kind) {
                case "reddit-image":
                    return response.code() == 404 ? "Image not found on Reddit" : null;
                case "reddit-video":
                    if (response.code() == 404) return "Video not found on Reddit";
                    if (response.code() == 403 && response.peekBody(128).string().trim().equals("Access denied"))
                        return "Reddit denied access to this video";
                    return null;
                case "imgur":
                    if (response.code() == 404 || (response.isSuccessful()
                            && ImgurMedia.isRemovalNotice("i.imgur.com", response.header("ETag"))))
                        return "Not available on Imgur";
                    String location = response.header("Location");
                    HttpUrl redirect = location == null ? null : request.url().resolve(location);
                    if (response.isRedirect() && redirect != null && "i.imgur.com".equals(redirect.host())
                            && "/removed.png".equals(redirect.encodedPath())) return "Deleted from Imgur";
                    return null;
                case "streamable":
                    if (response.code() != 404) return null;
                    String body = response.peekBody(2048).string().toLowerCase(Locale.ROOT);
                    if (body.contains("copyright")) return "Streamable reports a copyright restriction";
                    if (body.contains("violating the tos")) return "Streamable reports a terms-of-service restriction";
                    return "Video not available on Streamable";
                default: return null;
            }
        }
    }
}
