package app.morphe.extension.syncforreddit.ui.previews;

import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.view.View;

import androidx.annotation.Nullable;

import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Hidden previews drawn as a blur of the picture rather than Sync's solid cover, and spoiler
 * previews hidden too where the reader asks (issue #89).
 *
 * <p>Sync hides an NSFW preview, where its settings say to, by loading the picture as usual and
 * handing it a color filter that paints the whole of it one color: the picture is underneath all
 * along. So the filter is asked for as though the preview were not hidden, which keeps the dimming
 * of a post already read, and the view is blurred instead, with Android's own blur from
 * Android 12. Below that there is no blur to draw with, and Sync's cover stays.
 */
public final class HiddenPreviews {
    private HiddenPreviews() {}

    static final String COVER = "sync_up_preview_cover";
    static final String SPOILERS = "sync_up_cover_spoilers";
    static final String BLUR = "blur";

    /** Views blurred here, so that a view handed another post is given its sharpness back. */
    private static final Map<View, Boolean> BLURRED =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    public static boolean isPatchIncluded() {
        // Overridden by patch.
        return false;
    }

    /**
     * Whether a post's preview is hidden: Sync's own answer, and a spoiler where the reader asks
     * for spoiler previews to be hidden too. Stands in for Sync's question where a preview is
     * loaded.
     */
    public static boolean hidden(@Nullable xa.d post) {
        if (post == null) return false;
        try {
            if (post.Y()) return true;
            return isPatchIncluded() && SyncUpSettings.flag(SPOILERS, false) && post.T0();
        } catch (Throwable ex) {
            return false;
        }
    }

    /** Whether a post's preview is hidden for being a spoiler, where it is not NSFW. */
    static boolean spoilerHidden(xa.d post) {
        try {
            return !post.Y() && isPatchIncluded() && SyncUpSettings.flag(SPOILERS, false)
                    && post.T0();
        } catch (Throwable ex) {
            return false;
        }
    }

    /**
     * Asked as Sync works out the color filter for a picture, with whether it is hidden.
     *
     * @return Whether Sync should still cover it: false where it is blurred here instead.
     */
    public static boolean covered(View view, boolean hidden) {
        try {
            boolean blur = hidden && isPatchIncluded() && Build.VERSION.SDK_INT >= 31
                    && BLUR.equals(SyncUpSettings.word(COVER, "solid"));
            if (Build.VERSION.SDK_INT >= 31) {
                if (blur) {
                    view.setRenderEffect(blurFor(view));
                    BLURRED.put(view, Boolean.TRUE);
                } else if (BLURRED.remove(view) != null) {
                    view.setRenderEffect(null);
                }
            }
            return hidden && !blur;
        } catch (Throwable ex) {
            Logger.printInfo(() -> "previews: could not blur a preview: " + ex);
            return hidden;
        }
    }

    /** A blur strong enough that nothing can be made out, scaled to the picture. */
    @android.annotation.TargetApi(31)
    private static RenderEffect blurFor(View view) {
        float density = view.getResources().getDisplayMetrics().density;
        int shorter = Math.min(view.getWidth(), view.getHeight());
        float radius = shorter > 0 ? shorter / 6f : 24 * density;
        radius = Math.max(8 * density, Math.min(40 * density, radius));
        return RenderEffect.createBlurEffect(radius, radius, Shader.TileMode.CLAMP);
    }
}
