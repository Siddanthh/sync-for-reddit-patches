package app.morphe.extension.syncforreddit.ui.comments;

import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.RectF;
import android.text.Spanned;
import android.widget.TextView;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import java.util.ArrayList;
import java.util.List;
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
    private static final Map<String, int[]> videoShapes = bounded();
    private static final Map<nb.c, Pending> spans = new WeakHashMap<>();
    private static final Set<String> reading = new HashSet<>();
    // No second player or image loader. Only pending inline tiles use this bounded bitmap cache.
    private static final android.util.LruCache<String, Bitmap> BITMAPS =
            new android.util.LruCache<String, Bitmap>(8 * 1024 * 1024) {
                @Override protected int sizeOf(String key, Bitmap bitmap) { return bitmap.getByteCount(); }
            };
    private static final Paint TILE = new Paint(Paint.ANTI_ALIAS_FLAG | Paint.FILTER_BITMAP_FLAG);
    private static final byte[] LOADING_PNG = {
        -119,80,78,71,13,10,26,10,0,0,0,13,73,72,68,82,0,0,0,1,0,0,0,1,8,2,0,0,0,
        -112,119,83,-34,0,0,0,12,73,68,65,84,120,-100,99,80,80,80,0,0,0,-60,0,97,41,
        -107,-7,-80,0,0,0,0,73,69,78,68,-82,66,96,-126
    };
    private static volatile String placeholder;
    private static final class Pending {
        final String key, link;
        WeakReference<TextView> owner = new WeakReference<>(null);
        Pending(String link) { this.link = link; key = VideoPosters.key(link); }
    }

    /** True only when the exact native span binding and drawing hooks were installed. */
    public static boolean livePosterIncluded() { return false; }

    public static void rememberShape(String link, int wide, int tall) {
        if (!supported(link) || wide <= 0 || tall <= 0 || wide > 32768 || tall > 32768) return;
        synchronized (LOCK) { videoShapes.put(key(link), new int[]{wide, tall}); }
    }

    /** A single metadata path shared by the response and embedded-post parser. */
    static String metadataVideo(String asset, org.json.JSONObject about, String postId) {
        if (about == null || !"RedditVideo".equals(about.optString("e"))
                || asset == null || !asset.matches("[A-Za-z0-9]{1,64}")) return null;
        String identity = RedditVideoLinkExtension.videoPath(about.optString("hlsUrl"));
        if (identity == null || !identity.startsWith("link/") || !identity.endsWith("/asset/" + asset)
                || (postId != null && !identity.equals("link/" + postId + "/asset/" + asset))) return null;
        String video = RedditVideoLinkExtension.hlsUrl(identity);
        int width = about.optInt("x"), height = about.optInt("y");
        rememberShape(video, width, height);
        String poster = about.optString("thumbnailUrl");
        org.json.JSONObject still = about.optJSONObject("s");
        if (poster.isEmpty() && still != null) {
            poster = still.optString("u");
            width = still.optInt("x");
            height = still.optInt("y");
        }
        if (!trustedPoster(poster) || width <= 0 || height <= 0) {
            org.json.JSONArray previews = about.optJSONArray("p");
            org.json.JSONObject preview = previews == null ? null : previews.optJSONObject(0);
            if (preview != null) {
                poster = preview.optString("u");
                width = preview.optInt("x");
                height = preview.optInt("y");
            }
        }
        if (width > 0 && height > 0 && trustedPoster(poster)) {
            poster = poster.replace("&amp;", "&");
            InlineCommentMediaPatch.remember(poster, width, height);
            note(video, poster);
        } else {
            prefetch(video);
        }
        return video;
    }

    private static boolean trustedPoster(String text) {
        URI uri = https(text.replace("&amp;", "&"));
        return uri != null && Arrays.asList("i.redd.it", "preview.redd.it",
                "external-preview.redd.it", "i.redditmedia.com").contains(uri.getHost().toLowerCase(Locale.ROOT));
    }

    /** A valid tiny local image keeps the native loader's own lifecycle intact. */
    static synchronized String placeholderFor(String link) {
        if (!livePosterIncluded() || !supported(link)) return null;
        try {
            if (placeholder != null && new File(URI.create(placeholder)).isFile()) return placeholder;
            File file = new File(fileFor("loading").getParentFile(), "loading-v1.png");
            if (!file.isFile() || file.length() != LOADING_PNG.length) {
                try (FileOutputStream out = new FileOutputStream(file)) { out.write(LOADING_PNG); }
            }
            placeholder = android.net.Uri.fromFile(file).toString();
            return placeholder;
        } catch (Exception ignored) { return null; }
    }

    static boolean isPlaceholder(String url) {
        return url != null && url.equals(placeholder);
    }

    static int[] placeholderShape(String link) {
        synchronized (LOCK) {
            int[] known = videoShapes.get(key(link));
            // A small 16:9 tile for metadata without dimensions avoids an enormous empty box.
            return known == null ? new int[]{480, 270} : known;
        }
    }

    static boolean tracked(nb.c span) {
        synchronized (LOCK) { return spans.containsKey(span); }
    }

    static void track(nb.c span, String link) {
        synchronized (LOCK) { spans.put(span, new Pending(link)); }
    }

    /** Called at entry of the original native bind method, before its owner register is reused. */
    public static void bind(nb.c span, TextView owner) {
        Pending pending;
        synchronized (LOCK) {
            pending = spans.get(span);
            if (pending == null) return;
            pending.owner = new WeakReference<>(owner);
        }
        if (BITMAPS.get(pending.key) != null) return;
        requestBitmap(pending);
    }

    private static void requestBitmap(Pending pending) {
        // A still may have been generated before binding or evicted from the small memory cache.
        // Only the worker touches the disk/network. Deduplicate against active video extraction.
        synchronized (LOCK) {
            if (asking.contains(pending.key) || !reading.add(pending.key)) return;
        }
        try {
            WORKER.execute(() -> {
                try {
                    String url = stillFor(pending.link);
                    if (url != null && url.startsWith("file://")) {
                        File file = new File(URI.create(url));
                        // Only our own previously bounded poster files, not arbitrary mirror paths.
                        File expected = fileFor(pending.key);
                        if (expected.equals(file) && file.isFile()) {
                            BitmapFactory.Options bounds = new BitmapFactory.Options();
                            bounds.inJustDecodeBounds = true;
                            BitmapFactory.decodeFile(file.getPath(), bounds);
                            if (bounds.outWidth > 0 && bounds.outHeight > 0
                                    && bounds.outWidth <= MAX_SIDE && bounds.outHeight <= MAX_SIDE) {
                                Bitmap bitmap = BitmapFactory.decodeFile(file.getPath());
                                if (bitmap != null) publish(pending.key, bitmap);
                            }
                        }
                    }
                } catch (Exception | OutOfMemoryError ignored) {
                    // The tile and its native tap remain available.
                } finally { synchronized (LOCK) { reading.remove(pending.key); } }
            });
        } catch (RuntimeException rejected) {
            synchronized (LOCK) { reading.remove(pending.key); }
        }
    }

    private static void publish(String key, Bitmap frame) {
        BITMAPS.put(key, frame);
        // Invalidate only currently bound spans of this asset; recycled TextViews are not changed.
        List<WeakReference<nb.c>> waiting = new ArrayList<>();
        synchronized (LOCK) {
            for (Map.Entry<nb.c, Pending> entry : spans.entrySet()) {
                if (entry.getKey() != null && key.equals(entry.getValue().key))
                    waiting.add(new WeakReference<>(entry.getKey()));
            }
        }
        if (!waiting.isEmpty()) Utils.runOnMainThread(() -> {
            for (WeakReference<nb.c> reference : waiting) {
                nb.c span = reference.get();
                if (span == null) continue;
                Pending pending;
                synchronized (LOCK) { pending = spans.get(span); }
                TextView owner = pending == null ? null : pending.owner.get();
                if (owner == null || !owner.isAttachedToWindow()) continue;
                CharSequence text = owner.getText();
                if (text instanceof Spanned && ((Spanned)text).getSpanStart(span) >= 0) owner.invalidate();
            }
        });
    }

    /** Draw a pending video into its already-measured box, fitting rather than stretching. */
    static boolean drawTile(nb.c span, Canvas canvas, float left, int width, int height) {
        Pending pending;
        synchronized (LOCK) { pending = spans.get(span); }
        if (pending == null || width <= 0 || height <= 0) return false;
        TILE.setColor(0xff25282d);
        canvas.drawRect(left, 0, left + width, height, TILE);
        Bitmap frame = BITMAPS.get(pending.key);
        if (frame == null) {
            boolean local;
            synchronized (LOCK) {
                String url = stills.get(pending.key);
                local = url != null && url.startsWith("file://") && url.contains("/" + KEPT_IN + "/");
            }
            if (local) requestBitmap(pending);
        }
        if (frame != null && !frame.isRecycled()) {
            float scale = Math.min(width / (float)frame.getWidth(), height / (float)frame.getHeight());
            float w = frame.getWidth()*scale, h = frame.getHeight()*scale;
            float x = left + (width-w)/2, y = (height-h)/2;
            canvas.drawBitmap(frame, null, new RectF(x, y, x+w, y+h), TILE);
        }
        return true;
    }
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

    static String imgurPlaybackSource(String link) {
        String id = imgurId(link);
        return id == null ? null : "https://i.imgur.com/" + id + ".mp4";
    }

    private static String imgurId(String link) {
        if (link == null) return null;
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
        return link != null && (RedditVideoLinkExtension.videoPath(link) != null
                || RedditVideoLinkExtension.playerPath(link) != null || imgurId(link) != null);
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
        String key = VideoPosters.key(link);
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
            if (livePosterIncluded()) {
                Bitmap ready = frame;
                frame = null; // Cache owns the bitmap; never recycle while a view could draw it.
                publish(key, ready);
            }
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
