package app.morphe.extension.syncforreddit.ui.previews;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.graphics.drawable.GradientDrawable;
import android.view.Gravity;
import android.view.MotionEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.RelativeLayout;
import android.widget.TextView;
import androidx.annotation.Nullable;
import java.lang.ref.WeakReference;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;
import app.morphe.extension.syncforreddit.ui.ScreenMap;
import app.morphe.extension.syncforreddit.ui.haptics.Haptics;

/** Slide through the gallery using Sync's own image request and peek lifecycle. */
public final class AlbumPeek {
    private AlbumPeek() {}
    public static final String KEY = "sync_up_peek_album_swipe";
    private static final int RIGHT = 0, DOWN = 1, UP = 2;
    private static final Map<Activity, Gesture> GESTURES = new ScreenMap<>();
    private static final Map<Object, State> PEEKS = new WeakHashMap<>();

    private static final class Gesture {
        final float x, y;
        final int pointer;
        boolean invalid;
        State peek;
        Gesture(MotionEvent event) {
            x = event.getX(); y = event.getY(); pointer = event.getPointerId(0);
        }
    }
    private static final class State {
        final WeakReference<Object> fragment;
        final WeakReference<RelativeLayout> root;
        final WeakReference<Activity> activity;
        final List<String> pictures;
        final int way;
        final float step;
        WeakReference<TextView> label = new WeakReference<>(null);
        int page;
        boolean slid, released;
        State(Object fragment, RelativeLayout root, Activity activity, List<String> pictures, int way, float step) {
            this.fragment = new WeakReference<>(fragment);
            this.root = new WeakReference<>(root);
            this.activity = new WeakReference<>(activity);
            this.pictures = pictures;
            this.way = way; this.step = step;
        }
    }

    public static boolean isPatchIncluded() { return false; }
    public static boolean enabled() { return isPatchIncluded() && SyncUpSettings.flag(KEY, true); }

    /** Stub replaced with a checked bridge to the real native peek class. */
    public static boolean showNative(Object fragment, String address) { return false; }

    public static void opened(Object fragment, xa.d post, RelativeLayout root) {
        try {
            if (!enabled() || post == null || root == null || post.Y0() != 10 || post.Y()
                    || HiddenPreviews.spoilerHidden(post) || PEEKS.containsKey(fragment)) return;
            Activity activity = activity(root.getContext());
            Gesture gesture = activity == null ? null : GESTURES.get(activity);
            if (gesture == null || gesture.invalid || gesture.peek != null) return;
            List<String> pictures = GalleryPeekMetadata.get(post.U());
            if (pictures == null || pictures.size() < 2) return;
            // Use the activity's actual window dimensions, not the full physical display.
            View decor = activity.getWindow().getDecorView();
            float density = root.getResources().getDisplayMetrics().density;
            float right = Math.max(0, decor.getWidth() - gesture.x);
            float below = Math.max(0, decor.getHeight() - gesture.y);
            float above = Math.max(0, gesture.y);
            float needed = 36 * density * (pictures.size() - 1);
            int way = right >= needed || right >= Math.max(below, above) ? RIGHT : below >= above ? DOWN : UP;
            float room = way == RIGHT ? right : way == DOWN ? below : above;
            if (room < 30 * density) return;
            float step = Math.max(1f, Math.min(48 * density, room * .9f / (pictures.size() - 1)));
            State state = new State(fragment, root, activity, pictures, way, step);
            PEEKS.put(fragment, state);
            gesture.peek = state;
            addLabel(root, state);
            root.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) { }
                @Override public void onViewDetachedFromWindow(View view) {
                    view.removeOnAttachStateChangeListener(this);
                    close(state, false);
                }
            });
        } catch (Throwable ex) {
            Logger.printDebug(() -> "album peek: could not open: " + ex);
        }
    }

    /** Observe before BaseActivity consumes peek moves; never replace or mutate the event. */
    public static void touched(Activity activity, MotionEvent event) {
        try {
            int action = event.getActionMasked();
            if (action == MotionEvent.ACTION_DOWN) {
                Gesture old = GESTURES.remove(activity);
                if (old != null && old.peek != null) close(old.peek);
                if (enabled()) GESTURES.put(activity, new Gesture(event));
                return;
            }
            Gesture gesture = GESTURES.get(activity);
            if (gesture == null) return;
            State state = gesture.peek;
            if (action == MotionEvent.ACTION_CANCEL) {
                GESTURES.remove(activity);
                if (state != null) close(state);
                return;
            }
            if (action == MotionEvent.ACTION_UP) {
                GESTURES.remove(activity);
                if (state != null) state.released = true; // Native Y3 follows in the same dispatch.
                return;
            }
            if (event.getPointerCount() != 1 || action == MotionEvent.ACTION_POINTER_DOWN
                    || event.getPointerId(0) != gesture.pointer) gesture.invalid = true;
            if (gesture.invalid || state == null || action != MotionEvent.ACTION_MOVE || !enabled()) return;
            Object fragment = state.fragment.get();
            RelativeLayout root = state.root.get();
            if (fragment == null || root == null || !root.isAttachedToWindow()) { close(state); return; }
            float travel = state.way == RIGHT ? event.getX() - gesture.x
                    : state.way == DOWN ? event.getY() - gesture.y : gesture.y - event.getY();
            int page = Math.max(0, Math.min(state.pictures.size() - 1, (int) Math.floor(travel / state.step)));
            if (page == state.page) return;
            // A slide should never trigger a native save/share action when the finger lifts.
            state.slid = true;
            if (!showNative(fragment, state.pictures.get(page))) return;
            state.page = page;
            TextView label = state.label.get();
            if (label != null) label.setText(words(state));
            Haptics.perform(root, Haptics.TICK, Haptics.PEEK);
        } catch (Throwable ex) {
            Logger.printDebug(() -> "album peek: could not slide: " + ex);
        }
    }

    /** Called from the native release-action method; BaseActivity still dismisses the peek. */
    public static boolean skipRelease(Object fragment) {
        State state = PEEKS.get(fragment);
        if (state == null || !state.released) return false;
        boolean skip = state.slid;
        try { close(state); }
        catch (RuntimeException ex) { Logger.printDebug(() -> "album peek: cleanup failed: " + ex); }
        return skip;
    }

    private static void close(State state) { close(state, true); }

    private static void close(State state, boolean removeLabel) {
        Object fragment = state.fragment.get();
        if (fragment != null && PEEKS.get(fragment) == state) PEEKS.remove(fragment);
        Activity activity = state.activity.get();
        Gesture gesture = activity == null ? null : GESTURES.get(activity);
        if (gesture != null && gesture.peek == state) gesture.peek = null;
        TextView label = state.label.get();
        if (removeLabel && label != null && label.getParent() instanceof ViewGroup) ((ViewGroup) label.getParent()).removeView(label);
    }

    private static String words(State state) {
        String direction = state.way == RIGHT ? "right" : state.way == DOWN ? "down" : "up";
        return (state.page + 1) + " / " + state.pictures.size() + (state.page == 0 ? "  Slide " + direction : "");
    }

    private static void addLabel(RelativeLayout root, State state) {
        float density = root.getResources().getDisplayMetrics().density;
        TextView label = new TextView(root.getContext());
        label.setTextColor(0xffffffff);
        label.setTextSize(12);
        label.setGravity(Gravity.CENTER);
        label.setPadding(Math.round(10 * density), Math.round(4 * density), Math.round(10 * density), Math.round(4 * density));
        GradientDrawable background = new GradientDrawable();
        background.setColor(0xb0000000);
        background.setCornerRadius(99 * density);
        label.setBackground(background);
        label.setText(words(state));
        RelativeLayout.LayoutParams params = new RelativeLayout.LayoutParams(ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        params.addRule(RelativeLayout.ALIGN_PARENT_TOP);
        params.addRule(RelativeLayout.CENTER_HORIZONTAL);
        params.topMargin = Math.round(12 * density);
        root.addView(label, params);
        state.label = new WeakReference<>(label);
    }

    @Nullable private static Activity activity(Context context) {
        for (int i = 0; context != null && i < 16; i++) {
            if (context instanceof Activity) return (Activity) context;
            if (!(context instanceof ContextWrapper)) break;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }
}
