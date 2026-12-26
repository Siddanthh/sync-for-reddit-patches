package app.morphe.extension.syncforreddit.ui.video;

import androidx.annotation.Nullable;
import org.json.JSONArray;
import org.json.JSONObject;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import okhttp3.HttpUrl;

/** Signed Reddit GIF renditions, read from the same listing as the original asset. */
public final class GifVideos {
    private GifVideos() {}
    private static final long TTL = TimeUnit.MINUTES.toNanos(15);
    private static final class Entry {
        final String url;
        final long expires = System.nanoTime() + TTL;
        Entry(String url) { this.url = url; }
    }
    private static final Map<String, Entry> FILES = bounded();
    private static final Map<String, Entry> POSTS = bounded();
    private static Map<String, Entry> bounded() {
        return new LinkedHashMap<String, Entry>(64, 0.75f, true) {
            @Override protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) {
                return size() > 500;
            }
        };
    }

    public static boolean isPatchIncluded() { return false; }

    @Nullable public static String video(@Nullable String original) {
        if (!isPatchIncluded()) return null;
        String asset = gifAsset(original);
        return asset == null ? null : get(FILES, asset);
    }

    @Nullable public static String previewForPost(String id) { return get(POSTS, id); }

    @Nullable private static String get(Map<String, Entry> entries, String key) {
        synchronized (entries) {
            Entry entry = entries.get(key);
            if (entry == null) return null;
            if (System.nanoTime() - entry.expires >= 0) {
                entries.remove(key);
                return null;
            }
            return entry.url;
        }
    }
    private static void store(Map<String, Entry> entries, String key, String url) {
        synchronized (entries) { entries.put(key, new Entry(url)); }
    }

    // Only exact Reddit image CDN hosts and the same media asset. Preserve the signed query.
    @Nullable private static HttpUrl parse(@Nullable String raw) {
        if (raw == null || raw.length() > 4096) return null;
        HttpUrl url = HttpUrl.parse(raw.replace("&amp;", "&"));
        if (url == null || url.port() != (url.isHttps() ? 443 : 80)
                || !url.username().isEmpty() || !url.password().isEmpty() || url.fragment() != null) return null;
        return url;
    }
    @Nullable private static String asset(HttpUrl url, String extension) {
        String path = url.encodedPath();
        if (!path.matches("/[A-Za-z0-9]{1,80}\\." + extension)) return null;
        return path.substring(1, path.lastIndexOf('.'));
    }
    @Nullable private static String gifAsset(@Nullable String raw) {
        HttpUrl url = parse(raw);
        if (url == null || !(url.host().equals("i.redd.it") || url.host().equals("preview.redd.it"))
                || "mp4".equals(url.queryParameter("format"))) return null;
        return asset(url, "gif");
    }
    @Nullable private static String signedMp4(@Nullable String raw, String expectedAsset) {
        HttpUrl url = parse(raw);
        if (url == null || !url.isHttps() || !url.host().equals("preview.redd.it")
                || !"mp4".equals(url.queryParameter("format"))) return null;
        String signature = url.queryParameter("s");
        if (signature == null || signature.isEmpty()) return null;
        String actual = asset(url, "gif");
        if (actual == null) actual = asset(url, "mp4");
        if (!expectedAsset.equals(actual)) return null;
        // Avoid rebuilding or reordering the signature parameters.
        return raw.replace("&amp;", "&");
    }

    /** Used for bounded header reads as well as playback. */
    public static boolean trustedMp4(String raw) {
        HttpUrl url = parse(raw);
        if (url == null) return false;
        String id = asset(url, "gif");
        if (id == null) id = asset(url, "mp4");
        return id != null && signedMp4(raw, id) != null;
    }

    public static void note(JSONObject post, String postId) {
        // Reddit supplies both forms in an AnimatedImage metadata object (including comments).
        JSONObject media = post.optJSONObject("media_metadata");
        if (media != null) {
            Iterator<String> keys = media.keys();
            for (int i = 0; keys.hasNext() && i < 500; i++) {
                String key = keys.next();
                JSONObject item = media.optJSONObject(key);
                if (item == null || !"AnimatedImage".equals(item.optString("e"))) continue;
                JSONObject source = item.optJSONObject("s");
                if (source == null) continue;
                String original = gifAsset(source.optString("gif"));
                if (original == null || !original.equals(key)) continue;
                String rendition = signedMp4(source.optString("mp4"), original);
                if (rendition != null) store(FILES, original, rendition);
            }
        }
        // In a GIF post the signed MP4 instead lives in preview.images[].variants.mp4.source.
        if (postId.isEmpty()) return;
        String original = gifAsset(post.optString("url_overridden_by_dest"));
        if (original == null) original = gifAsset(post.optString("url"));
        if (original == null) return;
        JSONObject preview = post.optJSONObject("preview");
        JSONArray images = preview == null ? null : preview.optJSONArray("images");
        if (images == null) return;
        for (int i = 0; i < Math.min(20, images.length()); i++) {
            JSONObject image = images.optJSONObject(i);
            JSONObject variants = image == null ? null : image.optJSONObject("variants");
            JSONObject mp4 = variants == null ? null : variants.optJSONObject("mp4");
            JSONObject source = mp4 == null ? null : mp4.optJSONObject("source");
            String rendition = source == null ? null : signedMp4(source.optString("url"), original);
            if (rendition == null) continue;
            store(FILES, original, rendition);
            store(POSTS, postId, rendition);
            break;
        }
    }
}
