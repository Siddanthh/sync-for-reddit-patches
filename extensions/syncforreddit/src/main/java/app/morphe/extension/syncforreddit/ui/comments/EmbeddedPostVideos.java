package app.morphe.extension.syncforreddit.ui.comments;

import org.json.JSONObject;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Adapted from IMXEren/mix-patches RedditInlineVideo.expandPostEmbeds.
 * The native post parser sees an ordinary Markdown link, and the existing inline media
 * renderer can reserve a poster and route taps into Sync's native player. No new player.
 */
public final class EmbeddedPostVideos {
    private static final Pattern ID = Pattern.compile("[A-Za-z0-9]{1,64}");
    // Reddit emits the video embed as its own Markdown block. Do not expand examples in
    // code fences, quoted text, inline code, or indented code; leave unfamiliar syntax alone.
    private static final Pattern EMBED = Pattern.compile("^ {0,3}!\\[video\\]\\(([A-Za-z0-9]{1,64})([ \t]+\"[^\"\r\n]*\")?\\)[ \t]*$");

    private EmbeddedPostVideos() {}

    public static void expand(JSONObject post) {
        if (post == null) return;
        try {
            if (!InlineCommentMediaPatch.inlineEverything()) return;
            JSONObject metadata = post.optJSONObject("media_metadata");
            String body = post.optString("selftext", "");
            String postId = post.optString("id", "");
            if (metadata == null || body.length() > 512 * 1024 || !body.contains("![video](")
                    || !ID.matcher(postId).matches()) return;
            String[] lines = body.split("\\r?\\n", -1);
            StringBuilder expanded = new StringBuilder(body.length());
            char fence = 0;
            int fenceLength = 0;
            boolean changed = false;
            for (int i = 0; i < lines.length; i++) {
                String line = lines[i];
                String trim = line.trim();
                if (!trim.isEmpty() && (trim.charAt(0) == '`' || trim.charAt(0) == '~')) {
                    char mark = trim.charAt(0);
                    int count = 0;
                    while (count < trim.length() && trim.charAt(count) == mark) count++;
                    if (count >= 3) {
                        if (fence == 0) { fence = mark; fenceLength = count; }
                        else if (fence == mark && count >= fenceLength && trim.substring(count).trim().isEmpty()) {
                            fence = 0; fenceLength = 0;
                        }
                        if (i > 0) expanded.append('\n');
                        expanded.append(line);
                        continue;
                    }
                }
                if (fence == 0) {
                    Matcher match = EMBED.matcher(line);
                    if (match.matches()) {
                        String asset = match.group(1);
                        JSONObject video = metadata.optJSONObject(asset);
                        String link = VideoPosters.metadataVideo(asset, video, postId);
                        if (link != null) {
                            line = "[Video](" + link + (match.group(2) == null ? "" : match.group(2)) + ")";
                            changed = true;
                        }
                    }
                }
                if (i > 0) expanded.append('\n');
                expanded.append(line);
            }
            if (changed) post.put("selftext", expanded.toString());
        } catch (Exception | LinkageError ignored) {
            // Keep the original post on an unfamiliar object or format.
        }
    }
}
