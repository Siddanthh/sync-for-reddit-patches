package app.morphe.extension.syncforreddit.ui.previews;

import androidx.annotation.Nullable;
import app.morphe.extension.syncforreddit.gallery.GalleryRepair;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.TimeUnit;
import org.json.JSONArray;
import org.json.JSONObject;
import okhttp3.HttpUrl;

/** Ordered, bounded image addresses observed in the native Reddit response. */
final class GalleryPeekMetadata {
    private GalleryPeekMetadata() {}
    private static final int MAX_ITEMS = 40;
    private static final class Entry {
        final List<String> pictures;
        final long expires = System.nanoTime() + TimeUnit.MINUTES.toNanos(10);
        Entry(List<String> pictures) { this.pictures = Collections.unmodifiableList(pictures); }
    }
    private static final Map<String, Entry> GALLERIES = new LinkedHashMap<String, Entry>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Entry> eldest) { return size() > 128; }
    };

    @Nullable static List<String> get(String id) {
        synchronized (GALLERIES) {
            Entry entry = GALLERIES.get(id);
            if (entry == null) return null;
            if (System.nanoTime() - entry.expires >= 0) {
                GALLERIES.remove(id);
                return null;
            }
            for (String picture : entry.pictures) if (GalleryRepair.expired(picture)) {
                GALLERIES.remove(id);
                return null;
            }
            return entry.pictures;
        }
    }

    static void note(JSONObject post, String id) {
        if (id.isEmpty()) return;
        JSONObject source = post;
        if (!source.has("gallery_data")) {
            JSONArray parents = post.optJSONArray("crosspost_parent_list");
            JSONObject parent = parents == null ? null : parents.optJSONObject(0);
            if (parent == null || !("t3_" + parent.optString("id")).equals(post.optString("crosspost_parent"))) return;
            source = parent;
        }
        JSONObject data = source.optJSONObject("gallery_data");
        JSONObject meta = source.optJSONObject("media_metadata");
        JSONArray items = data == null ? null : data.optJSONArray("items");
        if (data == null) return;
        synchronized (GALLERIES) { GALLERIES.remove(id); }
        if (items == null || meta == null || items.length() < 2 || items.length() > MAX_ITEMS) return;
        List<String> pictures = new ArrayList<>(items.length());
        for (int i = 0; i < items.length(); i++) {
            JSONObject item = items.optJSONObject(i);
            String asset = item == null ? "" : item.optString("media_id");
            if (!asset.matches("[A-Za-z0-9]{1,80}")) return;
            JSONObject entry = meta.optJSONObject(asset);
            // Leave the native peek alone when any page is unknown, rather than renumbering it.
            String picture = entry == null ? null : still(entry, asset);
            if (picture == null) return;
            pictures.add(picture);
        }
        synchronized (GALLERIES) { GALLERIES.put(id, new Entry(pictures)); }
    }

    @Nullable private static String still(JSONObject entry, String asset) {
        String kind = entry.optString("e");
        if (!("Image".equals(kind) || "AnimatedImage".equals(kind))) return null;
        JSONArray previews = entry.optJSONArray("p");
        String best = null;
        int width = 0;
        if (previews != null) for (int i = 0; i < Math.min(32, previews.length()); i++) {
            JSONObject preview = previews.optJSONObject(i);
            if (preview == null) continue;
            int w = preview.optInt("x");
            String url = trusted(preview.optString("u"), asset);
            if (url == null || w <= 0) continue;
            if (best == null || (width < 960 && w > width) || (w >= 960 && w < width)) {
                best = url;
                width = w;
            }
        }
        if (best != null) return best;
        JSONObject source = entry.optJSONObject("s");
        if (source == null) return null;
        // Animated gallery entries need a still/preview; no unsigned MP4 or guessed image URL.
        return trusted(source.optString("u"), asset);
    }

    @Nullable private static String trusted(String raw, String asset) {
        if (raw.isEmpty() || raw.length() > 4096) return null;
        String address = raw.replace("&amp;", "&");
        HttpUrl url = HttpUrl.parse(address);
        if (url == null || !url.isHttps() || url.port() != 443 || !url.username().isEmpty()
                || !url.password().isEmpty() || url.fragment() != null
                || !(url.host().equals("i.redd.it") || url.host().equals("preview.redd.it"))) return null;
        String path = url.encodedPath();
        if (!path.matches("/" + asset + "\\.(?i:jpeg|jpg|png|webp|gif)")) return null;
        if ("mp4".equalsIgnoreCase(url.queryParameter("format")) || GalleryRepair.expired(address)) return null;
        return address;
    }
}
