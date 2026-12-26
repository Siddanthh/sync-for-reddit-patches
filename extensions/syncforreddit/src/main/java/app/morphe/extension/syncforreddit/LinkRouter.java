package app.morphe.extension.syncforreddit;

import app.mix.extension.syncforreddit.feeds.CustomFeedExtension;
import app.mix.extension.syncforreddit.media.video.RedditVideoLinkExtension;
import app.morphe.extension.shared.Utils;

import java.util.regex.Pattern;

/** Feature switches are rewritten independently. The URL register has one writer. */
public final class LinkRouter {
    private LinkRouter() {}
    public static boolean normalizeReddit() { return false; }
    public static boolean shares() { return false; }
    public static boolean videos() { return false; }
    public static boolean feeds() { return false; }
    public static boolean profiles() { return false; }

    // Mix's deleted-author handling, narrowed to an exact username or Reddit profile
    // link. Never consume a third-party link just because it ends in "[deleted]".
    private static final String DELETED = "(?:\\[deleted\\]|%5bdeleted%5d)";
    private static final Pattern DELETED_PROFILE = Pattern.compile(
            "(?:" + DELETED + "|(?:(?:https?:)?//(?:(?:www|old|new|m|sh|np)\\.)?reddit\\.com/|/?)"
                    + "(?:u|user)/" + DELETED + "/?(?:[?#][^\\s]*)?)",
            Pattern.CASE_INSENSITIVE);

    public static boolean deletedProfile(String value) {
        if (!profiles() || value == null || value.length() > 4096
                || !DELETED_PROFILE.matcher(value).matches()) return false;
        Utils.runOnMainThread(() -> gb.p.d("Deleted author, no profile to open"));
        return true;
    }

    public static String normalized(String url) {
        return normalizeReddit() ? LinkNormalizer.normalize(url) : url;
    }

    public static boolean consumed(String url) {
        return deletedProfile(url) || (url != null && shares() && FixSLinksPatch.patchResolveSLink(url));
    }

    public static String rewrite(String url) {
        if (url == null) return null;
        String next = videos() ? RedditVideoLinkExtension.fixVideoLink(url) : url;
        if (next == null) next = url;
        String routed = feeds() ? CustomFeedExtension.linkFor(next) : next;
        return routed == null ? next : routed;
    }
}
