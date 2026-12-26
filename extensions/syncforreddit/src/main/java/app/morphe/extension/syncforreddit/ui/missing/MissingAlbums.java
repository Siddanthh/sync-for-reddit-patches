package app.morphe.extension.syncforreddit.ui.missing;

import android.app.Activity;
import android.os.SystemClock;
import org.json.JSONArray;
import org.json.JSONObject;
import org.json.JSONTokener;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import okhttp3.HttpUrl;

/** Read the actual gallery response after repair, with no additional requests. */
public final class MissingAlbums {
    private MissingAlbums() {}
    private static final Pattern POST_ID = Pattern.compile("/(?:gallery|comments)/([a-z0-9]{1,16})(?:/|$)");
    private static final Map<String, Reason> WHY = new LinkedHashMap<String, Reason>(32, .75f, true) {
        @Override protected boolean removeEldestEntry(Map.Entry<String, Reason> entry) { return size() > 32; }
    };
    private static final class Reason {
        final String text;
        final long until = SystemClock.elapsedRealtime() + 120_000;
        Reason(String text) { this.text = text; }
    }
    public static void read(String response) {
        if (!MissingMedia.isPatchIncluded() || response == null || response.length() > 4 * 1024 * 1024) return;
        try {
            Object root = new JSONTokener(response).nextValue();
            JSONObject listing = root instanceof JSONArray ? ((JSONArray) root).optJSONObject(0)
                    : root instanceof JSONObject ? (JSONObject) root : null;
            if (listing == null) return;
            JSONObject post = listing.getJSONObject("data").getJSONArray("children").getJSONObject(0).getJSONObject("data");
            String id = post.optString("id", "");
            if (!id.matches("[a-z0-9]{1,16}")) return;
            JSONObject meta = post.optJSONObject("media_metadata");
            JSONObject gallery = post.optJSONObject("gallery_data");
            JSONArray items = gallery == null ? null : gallery.optJSONArray("items");
            // Don't attribute a parsing error to moderation when metadata or a crosspost survives.
            String words = (meta != null && meta.length() > 0) || (items != null && items.length() > 0)
                    || post.has("crosspost_parent_list") ? null : reason(post.optString("removed_by_category", ""));
            synchronized (WHY) {
                if (words == null) WHY.remove(id);
                else WHY.put(id, new Reason(words));
            }
        } catch (Exception ignored) { }
    }
    public static String wording(Activity album, String sync) {
        if (!MissingMedia.isPatchIncluded()) return sync;
        try {
            String raw = album.getIntent().getStringExtra("url_content");
            HttpUrl url = raw == null ? null : HttpUrl.parse(raw);
            if (url == null || !(url.host().equals("reddit.com") || url.host().endsWith(".reddit.com"))) return sync;
            Matcher id = POST_ID.matcher(url.encodedPath());
            if (!id.find()) return sync;
            synchronized (WHY) {
                Reason reason = WHY.get(id.group(1));
                return reason != null && reason.until > SystemClock.elapsedRealtime() ? reason.text : sync;
            }
        } catch (RuntimeException ignored) { return sync; }
    }
    private static String reason(String category) {
        switch (category) {
            case "moderator": return "Album post removed by a moderator";
            case "deleted": case "author": return "Album post deleted by its author";
            case "automod_filtered": return "Album post filtered by AutoModerator";
            case "copyright_takedown": return "Album post removed for copyright";
            case "reddit": case "anti_evil_ops": case "content_takedown": case "community_ops":
                return "Album post removed by Reddit";
            default: return null;
        }
    }
}
