package app.morphe.extension.syncforreddit.ui.comments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.media.MediaMetadataRetriever;
import java.io.File;
import java.io.FileOutputStream;
import java.io.InputStream;
import java.io.IOException;
import java.net.URI;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Comparator;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

import app.mix.extension.syncforreddit.media.video.RedditVideoLinkExtension;
import app.morphe.extension.shared.Utils;
import app.morphe.extension.syncforreddit.http.comments.PlayCommentVideoPatch;
import okhttp3.OkHttpClient;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/**
 * Shared inline-video poster cache. Bounded fetching, first-frame extraction and cache
 * eviction adapted from TheLastWallaby/revanced-redditsync CommentVideo.java.
 * Keep the existing Sync Up span, dimensions, play overlay and native tap router.
 */
public final class VideoPosters {
    private static final int MAX_VIDEO = 2 * 1024 * 1024;
    private static final int MAX_STILL = 256 * 1024;
    private static final int MAX_SIDE = 720;
    private static final int MAX_POSTERS = 300;
    private static final long RETRY_MS = 60_000;
    private static final String KEPT_IN = "sync-up-video-stills-v2";
    private static final Map<String, String> stills = bounded();
    private static final Map<String, Long> failed = bounded();
    private static final Set<String> asking = new HashSet<>();
    private static final Object LOCK = new Object();
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(
            2, 2, 30, TimeUnit.SECONDS, new ArrayBlockingQueue<>(16),
            new ThreadPoolExecutor.AbortPolicy());
    static { WORKER.allowCoreThreadTimeOut(true); }

    private static final class Client {
        static final OkHttpClient HTTP = new OkHttpClient.Builder()
                .followRedirects(false).followSslRedirects(false)
                .connectTimeout(5, TimeUnit.SECONDS).readTimeout(5, TimeUnit.SECONDS)
                .callTimeout(8, TimeUnit.SECONDS).build();
    }

    private VideoPosters() {}

    private static <V> Map<String, V> bounded() {
        return new LinkedHashMap<String, V>(64, .75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, V> entry) {
                return size() > 512;
            }
        };
    }

    private static URI https(String text) {
        try {
            URI uri = new URI(text);
            if (!"https".equalsIgnoreCase(uri.getScheme()) || uri.getHost() == null
                    || uri.getRawUserInfo() != null || (uri.getPort() != -1 && uri.getPort() != 443))
                return null;
            return uri;
        } catch (Exception ignored) { return null; }
    }

    private static String imgurId(String link) {
        URI u = https(link);
        if (u == null) return null;
        String host = u.getHost().toLowerCase(Locale.ROOT);
        if (!Arrays.asList("imgur.com", "www.imgur.com", "i.imgur.com").contains(host)) return null;
        String path = u.getRawPath();
        if (!path.matches("/[A-Za-z0-9]{5,32}\\.(?i:mp4|gifv)")) return null;
        return path.substring(1, path.lastIndexOf('.'));
    }

    private static String key(String link) {
        String reddit = RedditVideoLinkExtension.videoPath(link);
        if (reddit == null) reddit = RedditVideoLinkExtension.playerPath(link);
        if (reddit != null) return "reddit:" + reddit;
        String imgur = imgurId(link);
        return imgur == null ? link : "imgur:" + imgur;
    }

    private static boolean supported(String link) {
        return RedditVideoLinkExtension.videoPath(link) != null
                || RedditVideoLinkExtension.playerPath(link) != null || imgurId(link) != null;
    }

    /** Preserve explicit mirror/metadata posters; no automatic decoding of arbitrary URLs. */
    public static void note(String video, String still) {
        if (video == null || video.isEmpty() || still == null || still.isEmpty()) return;
        synchronized (LOCK) {
            stills.put(key(video), still);
            failed.remove(key(video));
        }
    }

    /** Queue supported videos without blocking parsing or the UI. */
    public static void prefetch(String link) {
        if (InlineCommentMediaPatch.inlineEverything() && supported(link)) stillFor(link);
    }

    public static String stillFor(String link) {
        if (link == null || link.isEmpty()) return null;
        String key = key(link);
        synchronized (LOCK) {
            String kept = stills.get(key);
            if (kept != null) {
                if (!kept.startsWith("file://")) return kept;
                try {
                    if (new File(URI.create(kept)).isFile()) return kept;
                } catch (IllegalArgumentException ignored) {}
                stills.remove(key);
            }
        }
        if (!supported(link)) return null;
        try {
            File out = fileFor(key);
            if (out.isFile()) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(out.getPath(), bounds);
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    out.setLastModified(System.currentTimeMillis());
                    return record(key, out, bounds.outWidth, bounds.outHeight);
                }
                out.delete();
            }
        } catch (Exception ignored) {}
        synchronized (LOCK) {
            Long retry = failed.get(key);
            if (retry != null && android.os.SystemClock.elapsedRealtime() < retry) return null;
            if (!asking.add(key)) return null;
        }
        try { WORKER.execute(() -> take(link, key)); }
        catch (RuntimeException rejected) { synchronized (LOCK) { asking.remove(key); } }
        return null;
    }

    private static String record(String key, File out, int width, int height) {
        String url = android.net.Uri.fromFile(out).toString();
        InlineCommentMediaPatch.remember(url, width, height);
        synchronized (LOCK) {
            // A metadata or mirror poster learned during decoding takes precedence.
            String old = stills.get(key);
            if (old != null) return old;
            stills.put(key, url);
            failed.remove(key);
        }
        return url;
    }

    private static void take(String link, String key) {
        File input = null, partial = null;
        Bitmap frame = null;
        try {
            File out = fileFor(key);
            input = File.createTempFile("video-", ".tmp", out.getParentFile());
            String imgur = imgurId(link);
            boolean hasStill = false;
            if (imgur != null) {
                try { hasStill = fetch("https://i.imgur.com/" + imgur + "h.jpg", input, MAX_STILL, false); }
                catch (IOException ignored) {}
            }
            if (hasStill) {
                BitmapFactory.Options bounds = new BitmapFactory.Options();
                bounds.inJustDecodeBounds = true;
                BitmapFactory.decodeFile(input.getPath(), bounds);
                if (bounds.outWidth > 0 && bounds.outHeight > 0) {
                    BitmapFactory.Options opts = new BitmapFactory.Options();
                    opts.inSampleSize = 1;
                    while (Math.max(bounds.outWidth, bounds.outHeight) / opts.inSampleSize > MAX_SIDE * 2)
                        opts.inSampleSize *= 2;
                    frame = BitmapFactory.decodeFile(input.getPath(), opts);
                }
            }
            if (frame == null) {
                String video = imgur != null ? "https://i.imgur.com/" + imgur + ".mp4"
                        : PlayCommentVideoPatch.posterSource(link);
                if (video == null || !fetch(video, input, MAX_VIDEO, true)) return;
                MediaMetadataRetriever reader = new MediaMetadataRetriever();
                try {
                    reader.setDataSource(input.getPath());
                    if (android.os.Build.VERSION.SDK_INT >= 27) {
                        int w = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                        int h = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                        if (w <= 0 || h <= 0) return;
                        double scale = Math.min(1d, MAX_SIDE / (double) Math.max(w, h));
                        frame = reader.getScaledFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC,
                                Math.max(1, (int)(w * scale)), Math.max(1, (int)(h * scale)));
                    } else {
                        int w = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_WIDTH));
                        int h = Integer.parseInt(reader.extractMetadata(MediaMetadataRetriever.METADATA_KEY_VIDEO_HEIGHT));
                        if (w <= 0 || h <= 0 || (long)w * h > 1920L * 1080) return;
                        frame = reader.getFrameAtTime(0, MediaMetadataRetriever.OPTION_CLOSEST_SYNC);
                    }
                } finally { try { reader.release(); } catch (Exception ignored) {} }
            }
            if (frame == null) return;
            double factor = Math.min(1d, MAX_SIDE / (double)Math.max(frame.getWidth(), frame.getHeight()));
            if (factor < 1) {
                Bitmap scaled = Bitmap.createScaledBitmap(frame, Math.max(1, (int)(frame.getWidth()*factor)),
                        Math.max(1, (int)(frame.getHeight()*factor)), true);
                if (scaled != frame) frame.recycle();
                frame = scaled;
            }
            partial = File.createTempFile("poster-", ".tmp", out.getParentFile());
            try (FileOutputStream stream = new FileOutputStream(partial)) {
                if (!frame.compress(Bitmap.CompressFormat.JPEG, 85, stream)) return;
            }
            if (!partial.renameTo(out)) return;
            record(key, out, frame.getWidth(), frame.getHeight());
            prune(out.getParentFile(), out);
        } catch (Exception | LinkageError | OutOfMemoryError ignored) {
            // Native link/card remains available.
        } finally {
            if (frame != null) frame.recycle();
            if (input != null) input.delete();
            if (partial != null) partial.delete();
            synchronized (LOCK) {
                asking.remove(key);
                if (!stills.containsKey(key))
                    failed.put(key, android.os.SystemClock.elapsedRealtime() + RETRY_MS);
            }
        }
    }

    /** Download only a bounded complete image or prefix of a public video. Never follow redirects. */
    private static boolean fetch(String link, File destination, int limit, boolean prefix) throws IOException {
        URI uri = https(link);
        if (uri == null || !Arrays.asList("v.redd.it", "i.imgur.com").contains(uri.getHost().toLowerCase(Locale.ROOT)))
            return false;
        Request.Builder request = new Request.Builder().url(link).header("Accept-Encoding", "identity");
        if (prefix) request.header("Range", "bytes=0-" + (limit - 1));
        try (Response response = Client.HTTP.newCall(request.get().build()).execute()) {
            ResponseBody body = response.body();
            if (body == null || (response.code() != 200 && !(prefix && response.code() == 206))) return false;
            if (!prefix && body.contentLength() > limit) return false;
            if (response.code() == 206) {
                String range = response.header("Content-Range");
                if (range == null || !range.startsWith("bytes 0-")) return false;
            }
            try (InputStream in = body.byteStream(); FileOutputStream out = new FileOutputStream(destination)) {
                byte[] bytes = new byte[8192];
                int total = 0;
                while (total < limit) {
                    int count = in.read(bytes, 0, Math.min(bytes.length, limit - total));
                    if (count < 0) return total > 0;
                    out.write(bytes, 0, count);
                    total += count;
                }
                return prefix || in.read() == -1;
            }
        }
    }

    private static File fileFor(String key) throws Exception {
        File dir = new File(Utils.getContext().getCacheDir(), KEPT_IN);
        if (!dir.isDirectory() && !dir.mkdirs() && !dir.isDirectory()) throw new IOException("Cache unavailable");
        byte[] hash = MessageDigest.getInstance("SHA-256").digest(key.getBytes(java.nio.charset.StandardCharsets.UTF_8));
        StringBuilder name = new StringBuilder(64);
        for (byte value : hash) name.append(String.format(Locale.ROOT, "%02x", value & 255));
        return new File(dir, name + ".jpg");
    }

    private static synchronized void prune(File dir, File newest) {
        File[] files = dir.listFiles((parent, name) -> name.endsWith(".jpg"));
        if (files == null || files.length <= MAX_POSTERS) return;
        Arrays.sort(files, Comparator.comparingLong(File::lastModified));
        for (int i = 0; i < files.length - 200; i++)
            if (!files[i].equals(newest)) files[i].delete();
    }
}
