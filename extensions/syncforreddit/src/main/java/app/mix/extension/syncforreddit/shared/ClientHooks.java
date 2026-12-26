package app.mix.extension.syncforreddit.shared;

import okhttp3.OkHttpClient;
import app.mix.extension.syncforreddit.restore.DeletedContentInterceptor;
import app.mix.extension.syncforreddit.chat.data.InboxInterceptor;
import app.mix.extension.syncforreddit.subreddit.HighlightsInterceptor;
import app.mix.extension.syncforreddit.subreddit.WeeklyStatsInterceptor;
import app.mix.extension.syncforreddit.subreddit.SubredditInfoInterceptor;
import app.mix.extension.syncforreddit.subreddit.SubredditRestrictionInterceptor;
import app.mix.extension.syncforreddit.api.ThreadPathInterceptor;
import app.mix.extension.syncforreddit.web.WebSessionFallbackInterceptor;
import app.mix.extension.syncforreddit.media.preview.WebpagePreviewInterceptor;
import app.mix.extension.syncforreddit.restore.MediaFallbackInterceptor;

/** Only the features included at patch time are enabled. No state is shared across patch runs. */
public final class ClientHooks {
    private ClientHooks() {}

    public static boolean useDeletedContentInterceptor() { return false; }
    public static boolean useInboxInterceptor() { return false; }
    public static boolean useHighlightsInterceptor() { return false; }
    public static boolean useWeeklyStatsInterceptor() { return false; }
    public static boolean useSubredditInfoInterceptor() { return false; }
    public static boolean useSubredditRestrictionInterceptor() { return false; }
    public static boolean useThreadPathInterceptor() { return false; }
    public static boolean useWebSessionFallbackInterceptor() { return false; }
    public static boolean useWebpagePreviewInterceptor() { return false; }
    public static boolean useMediaFallbackInterceptor() { return false; }

    private static boolean missing(OkHttpClient.Builder builder, Class<?> type) {
        for (okhttp3.Interceptor interceptor : builder.interceptors()) {
            if (type.isInstance(interceptor)) return false;
        }
        return true;
    }

    public static void api(OkHttpClient.Builder builder) {
        if (useDeletedContentInterceptor() && missing(builder, DeletedContentInterceptor.class)) DeletedContentInterceptor.install(builder);
        if (useSubredditRestrictionInterceptor() && missing(builder, SubredditRestrictionInterceptor.class)) SubredditRestrictionInterceptor.install(builder);
        if (useInboxInterceptor() && missing(builder, InboxInterceptor.class)) InboxInterceptor.install(builder);
        if (useHighlightsInterceptor() && missing(builder, HighlightsInterceptor.class)) HighlightsInterceptor.install(builder);
        if (useWeeklyStatsInterceptor() && missing(builder, WeeklyStatsInterceptor.class)) WeeklyStatsInterceptor.install(builder);
        if (useSubredditInfoInterceptor() && missing(builder, SubredditInfoInterceptor.class)) SubredditInfoInterceptor.install(builder);
        if (useThreadPathInterceptor() && missing(builder, ThreadPathInterceptor.class)) ThreadPathInterceptor.install(builder);
        if (useWebSessionFallbackInterceptor() && missing(builder, WebSessionFallbackInterceptor.class)) WebSessionFallbackInterceptor.install(builder);
    }

    public static void images(OkHttpClient.Builder builder) {
        if (useWebpagePreviewInterceptor() && missing(builder, WebpagePreviewInterceptor.class)) WebpagePreviewInterceptor.install(builder);
        if (useMediaFallbackInterceptor() && missing(builder, MediaFallbackInterceptor.class)) MediaFallbackInterceptor.install(builder);
    }
}
