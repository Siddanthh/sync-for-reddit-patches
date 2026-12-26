package app.morphe.extension.syncforreddit.ui.previews;

import androidx.annotation.NonNull;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.shared.requests.PatchedditInterceptor;
import app.morphe.extension.syncforreddit.ui.video.GifVideos;
import okhttp3.MediaType;
import okhttp3.Request;
import okhttp3.Response;
import okhttp3.ResponseBody;

/** Bounded, read-only metadata from Reddit listings for optional media badge details. */
public final class GalleryCounts extends PatchedditInterceptor {
    private static final int KEEP = 2000;

    private static final Map<String, Integer> COUNTS = new LinkedHashMap<String, Integer>(256,
            0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > KEEP;
        }
    };

    private static final Map<String, Integer> SECONDS = new LinkedHashMap<String, Integer>(256,
            0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Integer> eldest) {
            return size() > KEEP;
        }
    };

    /** @return How many seconds the post with this id runs, or 0 where not known. */
    public static int seconds(String id) {
        synchronized (SECONDS) {
            Integer seconds = SECONDS.get(id);
            return seconds == null ? 0 : seconds;
        }
    }

    /** @return How many pictures the gallery with this post id holds, or 0 where not known. */
    public static int of(String id) {
        synchronized (COUNTS) {
            Integer count = COUNTS.get(id);
            return count == null ? 0 : count;
        }
    }

    @Override
    public boolean isPatchIncluded() {
        return MediaBadges.isPatchIncluded() || GifVideos.isPatchIncluded() || AlbumPeek.isPatchIncluded();
    }

    @NonNull
    @Override
    protected Response doIntercept(@NonNull Chain chain) throws IOException {
        Request request = chain.request();
        Response response = chain.proceed(request);
        String host = request.url().host();
        boolean badges = MediaBadges.isPatchIncluded() && !MediaBadges.SYNC.equals(MediaBadges.style())
                && app.morphe.extension.syncforreddit.settings.SyncUpSettings.flag(MediaBadges.DETAILS, true);
        boolean gifs = GifVideos.isPatchIncluded();
        boolean peeking = AlbumPeek.enabled();
        if (!(host.equals("reddit.com") || host.endsWith(".reddit.com")) || (!badges && !gifs && !peeking)) return response;
        final long limit = 4L * 1024 * 1024;
        ResponseBody body = response.body();
        if (!response.isSuccessful() || body == null || body.contentLength() > limit) return response;
        MediaType type = body.contentType();
        if (type != null && !type.subtype().contains("json") && !type.type().equals("text")) return response;
        try (ResponseBody peek = response.peekBody(limit + 1)) {
            if (peek.contentLength() > limit) return response;
            String text = peek.string();
            if ((badges && (text.contains("\"gallery_data\"") || text.contains("\"reddit_video_preview\"")))
                    || ((gifs || badges) && text.contains("\"mp4\""))
                    || (peeking && text.contains("\"gallery_data\""))) note(text, badges, gifs || badges, peeking);
        } catch (Exception ex) {
            Logger.printInfo(() -> "gallery counts: could not read a listing: " + ex);
        }
        return response;
    }

    private static void noteLength(JSONObject post, String id) {
        JSONObject preview = post.optJSONObject("preview");
        JSONObject moving = preview == null ? null : preview.optJSONObject("reddit_video_preview");
        int seconds = moving == null ? 0 : moving.optInt("duration", 0);
        if (seconds > 0) synchronized (SECONDS) { SECONDS.put(id, seconds); }
    }

    static void note(String text, boolean badges, boolean gifs, boolean peeking) throws Exception {
        Object root = text.trim().startsWith("[") ? new JSONArray(text) : new JSONObject(text);
        walk(root, 0, new int[] { 20000 }, badges, gifs, peeking);
    }

    private static void walk(Object node, int depth, int[] remaining, boolean badges, boolean gifs, boolean peeking) {
        if (depth > 32 || remaining[0]-- <= 0) return;
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int at = 0; at < array.length() && remaining[0] > 0; at++)
                walk(array.opt(at), depth + 1, remaining, badges, gifs, peeking);
            return;
        }
        if (!(node instanceof JSONObject)) return;
        JSONObject object = (JSONObject) node;
        JSONObject gallery = object.optJSONObject("gallery_data");
        String id = object.optString("id", "");
        if (!id.matches("[a-z0-9]{1,16}")) id = "";
        if (badges && gallery != null && !id.isEmpty()) {
            JSONArray items = gallery.optJSONArray("items");
            if (items != null) {
                synchronized (COUNTS) {
                    COUNTS.put(id, items.length());
                }
            }
        }
        if (badges && !id.isEmpty()) noteLength(object, id);
        if (peeking && (gallery != null || object.has("crosspost_parent_list"))) GalleryPeekMetadata.note(object, id);
        if (gifs && (object.has("media_metadata") || object.has("preview"))) GifVideos.note(object, id);
        for (String key : new String[] {"data", "children", "replies", "json", "things", "crosspost_parent_list"}) {
            Object child = object.opt(key);
            if (child instanceof JSONObject || child instanceof JSONArray)
                walk(child, depth + 1, remaining, badges, gifs, peeking);
        }
    }
}
