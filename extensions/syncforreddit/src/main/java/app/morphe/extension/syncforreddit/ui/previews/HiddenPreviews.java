package app.morphe.extension.syncforreddit.ui.previews;

import android.graphics.ColorFilter;
import android.graphics.RenderEffect;
import android.graphics.Shader;
import android.os.Build;
import android.graphics.drawable.Drawable;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewConfiguration;
import android.view.ViewTreeObserver;
import android.widget.ImageView;

import androidx.annotation.Nullable;

import java.lang.ref.WeakReference;
import java.util.Map;

import app.morphe.extension.syncforreddit.ui.ScreenMap;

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
    static final String TAP = "sync_up_tap_to_show_preview";
    static final String THREAD = "sync_up_hide_in_thread";

    // Each binding owns its own state. Never hold a post, view, drawable or activity strongly.
    private static final Map<View, State> BOUND = new ScreenMap<>();
    private static final Map<View, Boolean> WATCHED = new ScreenMap<>();
    private static final Map<View, Touch> TOUCHES = new ScreenMap<>();

    private static final class State {
        final String id;
        final boolean thread;
        boolean revealed;
        boolean coveredNow;
        WeakReference<Drawable> drawn = new WeakReference<>(null);

        State(String id, boolean thread) {
            this.id = id;
            this.thread = thread;
        }
    }

    private static final class Touch {
        final State state;
        final float x, y;
        final long time;
        boolean moved;

        Touch(State state, MotionEvent event) {
            this.state = state;
            x = event.getX();
            y = event.getY();
            time = event.getEventTime();
        }
    }

    /** Called at the start of a native preview binding, before it loads or sizes the image. */
    public static void bind(View view, @Nullable xa.d post, boolean thread) {
        State previous = BOUND.remove(view);
        if (!isPatchIncluded() || post == null) return;
        try {
            if (!SyncUpSettings.flag(TAP, false) && !SyncUpSettings.flag(THREAD, false)) return;
            if (!hidden(post)) return;
            State state = new State(post.U(), thread);
            // A vote/refresh of the same row may rebind it, but recycled rows must start covered.
            state.revealed = previous != null && state.id != null && state.id.equals(previous.id)
                    && previous.thread == thread && previous.revealed;
            BOUND.put(view, state);
            if (thread || state.revealed) watch(view);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "previews: could not bind preview options: " + ex);
        }
    }

    private static boolean keepInThread(State state) {
        return state != null && state.thread
                && !(state.revealed && SyncUpSettings.flag(TAP, false))
                && SyncUpSettings.flag(THREAD, false);
    }

    /** Only the second native whole-image question gates the cover, not the layout or dimming. */
    public static boolean shownWhole(View view, boolean whole) {
        try {
            State state = BOUND.get(view);
            if (keepInThread(state)) return false;
            if (whole) {
                if (state != null) state.coveredNow = false;
                clearBlur(view);
            }
        } catch (Throwable ignored) { }
        return whole;
    }

    private static boolean canReveal(View view, State state) {
        return state != null && state.coveredNow && !state.revealed && view instanceof ImageView
                && ((ImageView) view).getDrawable() != null && SyncUpSettings.flag(TAP, false);
    }

    /** Intercept only a covered preview's opted-in gesture. Native listeners stay installed. */
    public static boolean touch(View view, MotionEvent event) {
        try {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                TOUCHES.remove(view);
                State state = BOUND.get(view);
                if (!canReveal(view, state)) return false;
                TOUCHES.put(view, new Touch(state, event));
                return true;
            }
            Touch touch = TOUCHES.get(view);
            if (touch == null) return false;
            int slop = ViewConfiguration.get(view.getContext()).getScaledTouchSlop();
            if (event.getPointerCount() != 1 || Math.abs(event.getX() - touch.x) > slop
                    || Math.abs(event.getY() - touch.y) > slop) touch.moved = true;
            if (action == MotionEvent.ACTION_CANCEL || action == MotionEvent.ACTION_UP) {
                TOUCHES.remove(view);
                if (action == MotionEvent.ACTION_UP && !touch.moved
                        && event.getEventTime() - touch.time < ViewConfiguration.getLongPressTimeout()
                        && BOUND.get(view) == touch.state) reveal(view);
            } else if (action == MotionEvent.ACTION_POINTER_DOWN) touch.moved = true;
            // Do not disallow parent interception. Scroll/cancel still belongs to the parent.
            return true;
        } catch (Throwable ex) {
            boolean consumed = TOUCHES.remove(view) != null;
            return consumed;
        }
    }

    /** Also handles accessibility/native click actions on the image itself. */
    public static boolean reveal(View view) {
        State state = BOUND.get(view);
        if (!canReveal(view, state)) return false;
        try {
            state.revealed = true;
            state.coveredNow = false;
            refresh((ImageView) view, state);
            watch(view);
            view.sendAccessibilityEvent(android.view.accessibility.AccessibilityEvent.TYPE_VIEW_CLICKED);
            return true;
        } catch (Throwable ex) {
            state.revealed = false;
            state.coveredNow = true;
            try { refresh((ImageView) view, state); } catch (Throwable ignored) { }
            Logger.printInfo(() -> "previews: could not reveal preview: " + ex);
            return true; // Never open the image accidentally on a failed first tap.
        }
    }

    private static void refresh(ImageView view, State state) {
        Drawable drawable = view.getDrawable();
        if (drawable == null) return;
        state.drawn = new WeakReference<>(drawable);
        ColorFilter filter = view.getColorFilter();
        if (filter == null) drawable.clearColorFilter();
        else drawable.setColorFilter(filter);
        view.invalidate();
    }

    /** Some thread images arrive outside the native filter path; reapply only on a new drawable. */
    private static void watch(View view) {
        if (!(view instanceof ImageView) || WATCHED.put(view, Boolean.TRUE) != null) return;
        ImageView image = (ImageView) view;
        ViewTreeObserver.OnPreDrawListener listener = () -> {
            try {
                State state = BOUND.get(view);
                Drawable drawable = image.getDrawable();
                if (state != null && drawable != null && state.drawn.get() != drawable
                        && (keepInThread(state) || state.revealed)) refresh(image, state);
            } catch (Throwable ex) {
                Logger.printDebug(() -> "previews: could not refresh preview cover: " + ex);
            }
            return true;
        };
        view.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
            @Override public void onViewAttachedToWindow(View attached) {
                attached.getViewTreeObserver().addOnPreDrawListener(listener);
            }
            @Override public void onViewDetachedFromWindow(View detached) {
                ViewTreeObserver observer = detached.getViewTreeObserver();
                if (observer.isAlive()) observer.removeOnPreDrawListener(listener);
                TOUCHES.remove(detached);
            }
        });
        if (view.isAttachedToWindow()) view.getViewTreeObserver().addOnPreDrawListener(listener);
    }

    private static void clearBlur(View view) {
        if (Build.VERSION.SDK_INT >= 31 && BLURRED.remove(view) != null) view.setRenderEffect(null);
    }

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
            State state = BOUND.get(view);
            if (state != null) {
                if (state.revealed && SyncUpSettings.flag(TAP, false)) hidden = false;
                else if (keepInThread(state)) hidden = true;
                state.coveredNow = hidden;
            }
            boolean blur = hidden && isPatchIncluded() && Build.VERSION.SDK_INT >= 31
                    && BLUR.equals(SyncUpSettings.word(COVER, "solid"));
            if (Build.VERSION.SDK_INT >= 31) {
                if (blur) {
                    view.setRenderEffect(blurFor(view));
                    BLURRED.put(view, Boolean.TRUE);
                } else {
                    clearBlur(view);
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
