package app.morphe.extension.syncforreddit.ui.video;

import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Optional badge duration from a bounded prefix of a verified signed GIF rendition. */
public final class GifDuration {
    private GifDuration() {}
    private static final int MAX_BYTES = 65536;
    private static final Object LOCK = new Object();
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(2, 2, 30L,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(12), task -> {
                Thread t = new Thread(task, "sync-gif-duration");
                t.setDaemon(true);
                return t;
            });
    private static final class Client {
        static final OkHttpClient INSTANCE = new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false)
                .connectTimeout(3, TimeUnit.SECONDS).readTimeout(3, TimeUnit.SECONDS)
                .callTimeout(4, TimeUnit.SECONDS).build();
    }
    public interface Listener { void finished(int seconds); }
    private static final class Result {
        final int seconds;
        final long expires;
        Result(int seconds) {
            this.seconds = seconds;
            expires = System.nanoTime() + TimeUnit.MINUTES.toNanos(seconds > 0 ? 30 : 3);
        }
    }
    private static final Map<String, Result> RESULTS = new LinkedHashMap<String, Result>(64, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Result> eldest) {
            return size() > 500;
        }
    };
    private static final Map<String, List<Listener>> PENDING = new LinkedHashMap<>();

    public static void request(String url, Listener listener) {
        if (!GifVideos.trustedMp4(url)) return;
        Result cached;
        synchronized (LOCK) {
            cached = RESULTS.get(url);
            if (cached != null && System.nanoTime() - cached.expires >= 0) {
                RESULTS.remove(url);
                cached = null;
            }
            if (cached == null) {
                List<Listener> waiting = PENDING.get(url);
                if (waiting != null) {
                    if (waiting.size() < 8) waiting.add(listener);
                    return;
                }
                waiting = new ArrayList<>();
                waiting.add(listener);
                PENDING.put(url, waiting);
                try { WORK.execute(() -> load(url)); }
                catch (RejectedExecutionException full) { PENDING.remove(url); }
                return;
            }
        }
        if (cached.seconds > 0) listener.finished(cached.seconds);
    }

    private static void load(String url) {
        int seconds = 0;
        try { seconds = read(url); }
        catch (Exception | LinkageError ignored) { }
        List<Listener> listeners;
        synchronized (LOCK) {
            RESULTS.put(url, new Result(seconds));
            listeners = PENDING.remove(url);
        }
        if (seconds <= 0 || listeners == null) return;
        for (Listener listener : listeners) {
            try { listener.finished(seconds); } catch (RuntimeException ignored) { }
        }
    }

    private static int read(String url) throws Exception {
        // A dedicated credential-free client; never follow redirects or fetch the rest of the GIF.
        Request request = new Request.Builder().url(url).header("Range", "bytes=0-65535")
                .header("Accept-Encoding", "identity").build();
        try (Response response = Client.INSTANCE.newCall(request).execute()) {
            ResponseBody body = response.body();
            if (body == null || (response.code() != 200 && response.code() != 206)) return 0;
            if (response.code() == 206) {
                String range = response.header("Content-Range");
                if (range == null || !range.startsWith("bytes 0-")) return 0;
            }
            byte[] head = new byte[MAX_BYTES];
            int count = 0;
            try (InputStream stream = body.byteStream()) {
                while (count < head.length) {
                    int n = stream.read(head, count, head.length - count);
                    if (n <= 0) break;
                    count += n;
                }
            }
            return duration(head, count);
        }
    }

    /** Read a real mvhd child of moov, with full box bounds; do not scan arbitrary bytes. */
    static int duration(byte[] b, int n) {
        for (int at = 0; at <= n - 8;) {
            int header = header(b, n, at);
            long size = size(b, n, at);
            if (header == 0 || size < header || size > Long.MAX_VALUE - at) return 0;
            long end = (long) at + size;
            if (type(b, at + 4, "moov")) {
                int limit = (int) Math.min(end, n);
                for (int child = at + header; child <= limit - 8;) {
                    int h = header(b, limit, child);
                    long s = size(b, limit, child);
                    if (h == 0 || s < h || s > end - child) return 0;
                    long stop = (long) child + s;
                    if (type(b, child + 4, "mvhd")) {
                        int payload = child + h;
                        if (payload >= limit) return 0;
                        int version = b[payload] & 255;
                        int need = version == 0 ? 20 : version == 1 ? 32 : 0;
                        if (need == 0 || (long) payload + need > Math.min(stop, limit)) return 0;
                        long scale = u32(b, payload + (version == 0 ? 12 : 20));
                        long ticks = version == 0 ? u32(b, payload + 16) : u64(b, payload + 24);
                        if (scale <= 0 || ticks <= 0) return 0;
                        double seconds = (double) ticks / scale;
                        return seconds <= 86400 ? Math.max(1, (int) Math.round(seconds)) : 0;
                    }
                    if (stop > limit) return 0;
                    child = (int) stop;
                }
                return 0;
            }
            if (end > n) return 0;
            at = (int) end;
        }
        return 0;
    }
    private static boolean type(byte[] bytes, int offset, String type) {
        for (int i = 0; i < 4; i++) if (bytes[offset + i] != type.charAt(i)) return false;
        return true;
    }
    private static int header(byte[] b, int end, int at) {
        return u32(b, at) == 1 ? (at <= end - 16 ? 16 : 0) : 8;
    }
    private static long size(byte[] b, int end, int at) {
        long s = u32(b, at);
        // A size-zero box extends to EOF, which is unknown in a prefix. Do not guess.
        if (s == 0) return 0;
        return s == 1 ? (at <= end - 16 ? u64(b, at + 8) : 0) : s;
    }
    private static long u32(byte[] b, int at) {
        return ((b[at] & 255L) << 24) | ((b[at + 1] & 255L) << 16)
                | ((b[at + 2] & 255L) << 8) | (b[at + 3] & 255L);
    }
    private static long u64(byte[] b, int at) {
        long hi = u32(b, at);
        return hi > 0x7FFFFFFFL ? -1 : (hi << 32) | u32(b, at + 4);
    }
}
