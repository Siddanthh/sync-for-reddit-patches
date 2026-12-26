package app.mix.extension.syncforreddit.shared;

import app.morphe.extension.syncforreddit.ui.filters.ContentFilters;
import app.morphe.extension.syncforreddit.ui.icons.IconSets;
import app.morphe.extension.syncforreddit.ui.views.ViewModes;
import app.morphe.extension.syncforreddit.ultra.PaintsAndTags;
import app.mix.extension.syncforreddit.feeds.CustomFeedExtension;
import app.morphe.extension.syncforreddit.mirrored.MirroredOutwards;
import app.morphe.extension.syncforreddit.mirrored.MirroredViews;
import app.morphe.extension.syncforreddit.api.ClientRows;
import app.morphe.extension.syncforreddit.ui.lock.AccountPin;
import app.morphe.extension.syncforreddit.settings.AutoBackup;
import app.morphe.extension.syncforreddit.settings.S3Backup;
import app.morphe.extension.syncforreddit.settings.SettingsAlerts;
import app.morphe.extension.syncforreddit.ui.comments.InlineMediaRows;
import app.morphe.extension.syncforreddit.ui.feedback.ProblemSettings;
import app.morphe.extension.syncforreddit.http.instagram.InstagramSettings;
import app.morphe.extension.syncforreddit.http.x.XSettings;

/** Flags are rewritten per APK. No mutable registration state crosses patch runs. */
public final class SyncHooks {
    private SyncHooks() {}

    public static boolean useContentFilters() { return false; }
    public static boolean useIconSets() { return false; }
    public static boolean useViewModes() { return false; }
    public static boolean usePaintsAndTags() { return false; }
    public static boolean useClientRows() { return false; }
    public static boolean useAccountPin() { return false; }
    public static boolean useAutoBackup() { return false; }
    public static boolean useS3Backup() { return false; }
    public static boolean useSettingsAlerts() { return false; }
    public static boolean useInlineMediaRows() { return false; }
    public static boolean useProblemSettings() { return false; }
    public static boolean useInstagramSettings() { return false; }
    public static boolean useXSettings() { return false; }
    public static boolean useNavButtons() { return false; }
    public static boolean useFloatingBar() { return false; }
    public static boolean useStyleFab() { return false; }
    public static boolean useFabButtons() { return false; }
    public static boolean useCommentBar() { return false; }
    public static boolean useNavigationPill() { return false; }
    public static boolean useMirrors() { return false; }
    public static boolean useFeeds() { return false; }

    public static boolean useInteractive() { return false; }
    public static boolean usePolls() { return false; }

    public static String postBody(android.content.ContentValues values, String original) {
        String html = useInteractive()
                ? app.morphe.extension.syncforreddit.ui.interactive.InteractivePosts.body(original)
                : original;
        return usePolls() ? app.morphe.extension.syncforreddit.ui.polls.Polls.body(values, html) : html;
    }

    public static void settle(pa.d screen) {
        if (app.morphe.extension.syncforreddit.ui.mature.MatureContentDialog.isPatchIncluded())
            app.morphe.extension.syncforreddit.ui.mature.MatureContentDialog.settle(screen);
        if (useContentFilters()) ContentFilters.settle(screen);
        if (useIconSets()) IconSets.settle(screen);
        if (useViewModes()) ViewModes.settle(screen);
        if (usePaintsAndTags()) PaintsAndTags.settle(screen);
        if (useClientRows()) ClientRows.settle(screen);
        if (useAccountPin()) AccountPin.settle(screen);
        if (useAutoBackup()) AutoBackup.settle(screen);
        if (useS3Backup()) S3Backup.settle(screen);
        if (useSettingsAlerts()) SettingsAlerts.settle(screen);
        if (useInlineMediaRows()) InlineMediaRows.settle(screen);
        if (useProblemSettings()) ProblemSettings.settle(screen);
        if (useInstagramSettings()) InstagramSettings.settle(screen);
        if (useXSettings()) XSettings.settle(screen);
        if (useNavButtons()) app.morphe.extension.syncforreddit.ui.nav.NavButtons.settle(screen);
        if (useFabButtons()) app.morphe.extension.syncforreddit.ui.fab.FabButtons.settle(screen);
        if (useCommentBar()) app.morphe.extension.syncforreddit.ui.navigation.CommentBar.settle(screen);
        if (useNavigationPill()) app.morphe.extension.syncforreddit.ui.navigation.PillButtons.settle(screen);
        if (app.morphe.extension.syncforreddit.ui.sheet.PostMenu.isPatchIncluded())
            app.morphe.extension.syncforreddit.ui.sheet.PostMenu.settle(screen);
        if (app.morphe.extension.syncforreddit.ui.swipe.SwipeChoices.isPatchIncluded())
            app.morphe.extension.syncforreddit.ui.swipe.SwipeChoices.settle(screen);
    }

    public static void bottomDressed(android.view.View bar) {
        if (useNavButtons()) app.morphe.extension.syncforreddit.ui.nav.BottomNavigationItems.attach(bar);
        if (useFloatingBar()) app.morphe.extension.syncforreddit.ui.nav.FloatingBar.dress(bar);
    }

    public static void railDressed(android.view.View bar) {
        if (useNavButtons()) app.morphe.extension.syncforreddit.ui.nav.BottomNavigationItems.attach(bar);
        if (useFloatingBar()) app.morphe.extension.syncforreddit.ui.nav.FloatingBar.dressRail(bar);
    }

    public static void fabColored(android.view.View button) {
        if (useStyleFab()) app.morphe.extension.syncforreddit.ui.style.Styles.fab(button);
        if (useFloatingBar()) app.morphe.extension.syncforreddit.ui.nav.FloatingBar.alone(button);
    }

    public static void commentsShown(Object fragment, android.view.View view) {
        if (useCommentBar()) app.morphe.extension.syncforreddit.ui.navigation.CommentBar.commentsShown(fragment, view);
        if (useNavigationPill()) app.morphe.extension.syncforreddit.ui.navigation.NavigationPill.commentsShown(fragment, view);
    }

    public static boolean archived(xa.d post) {
        return post != null && (useMirrors() ? MirroredViews.archivedBadge(post) : post.d())
                && (!useFeeds() || !CustomFeedExtension.isSyntheticPost(post));
    }

    public static boolean locked(xa.d post) {
        return post != null && (useMirrors() ? MirroredViews.lockedBadge(post) : post.m0())
                && (!useFeeds() || !CustomFeedExtension.isSyntheticPost(post));
    }

    public static String external(String url) {
        if (url == null) return null;
        if (useFeeds()) {
            String resolved = CustomFeedExtension.shareUrl(url);
            if (!url.equals(resolved)) return resolved;
        }
        return useMirrors() ? MirroredOutwards.outwardsToTheInstance(url) : url;
    }
}
