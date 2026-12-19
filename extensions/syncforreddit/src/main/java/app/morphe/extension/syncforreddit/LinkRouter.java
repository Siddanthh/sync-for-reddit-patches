package app.morphe.extension.syncforreddit;

import app.mix.extension.syncforreddit.feeds.CustomFeedExtension;
import app.mix.extension.syncforreddit.media.video.RedditVideoLinkExtension;

/** Feature switches are rewritten independently. The URL register has one writer. */
public final class LinkRouter {
    private LinkRouter() {}
    public static boolean normalizeReddit() { return false; }
    public static boolean shares() { return false; }
    public static boolean videos() { return false; }
    public static boolean feeds() { return false; }

    public static String normalized(String url) {
        return normalizeReddit() ? LinkNormalizer.normalize(url) : url;
    }

    public static boolean consumed(String url) {
        return url != null && shares() && FixSLinksPatch.patchResolveSLink(url);
    }

    public static String rewrite(String url) {
        if (url == null) return null;
        String next = videos() ? RedditVideoLinkExtension.fixVideoLink(url) : url;
        if (next == null) next = url;
        String routed = feeds() ? CustomFeedExtension.linkFor(next) : next;
        return routed == null ? next : routed;
    }
}
