package app.morphe.extension.syncforreddit.ui.expressive;

import android.graphics.drawable.Drawable;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ImageView;
import android.widget.ProgressBar;

import java.util.Map;
import android.view.ViewTreeObserver;
import com.google.android.material.progressindicator.BaseProgressIndicator;

import app.morphe.extension.shared.Logger;

/**
 * Sync's spinners as Material 3 Expressive's loading indicator: pull to refresh's circle, and
 * the viewer's and the album's spinners. Where chosen, a download's ring in the viewer is wavy.
 */
final class Spinners {
    private Spinners() {}

    /** The pull-to-refresh layouts, whose one image is androidx's spinner circle. */
    private static final String[] REFRESHING = {
            "swipeRefresh", "fragment_comments_swipe_refresh_layout", "fragment_messages_str"};
    /** Material's spinners in the viewer and the album. */
    private static final String[] SPINNERS = {"ipb_indeterminate", "fragment_multi_image_progress",
            "dialog_fragment_image_preview_progress", "fragment_saved_progress",
            "abstract_radio_selection_dialog_bottom_sheet_progress_bar"};
    /** A web page's loading bar, a thin line across the top. */
    private static final String PAGE_LOADING = "webview_progressbar";
    /** The viewer's ring for a download's progress. */
    private static final String DOWNLOADING = "ipb_downloading";

    /** Each circle's own drawing, given back where the style is off. */
    private static final Map<ImageView, Drawable> circles = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();
    /** What was laid over each of Material's spinners. */
    private static final Map<View, Drawable> over = new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    static boolean nothingWorn() {
        return circles.isEmpty() && over.isEmpty() && heights.isEmpty() && tints.isEmpty()
                && materialColors.isEmpty();
    }

    static void dress(View root, boolean on, boolean dark, float density) {
        for (String name : REFRESHING) {
            for (View layout : ExpressiveLook.all(root, name)) {
                if (!(layout instanceof ViewGroup)) continue;
                ViewGroup parts = (ViewGroup) layout;
                for (int at = 0; at < parts.getChildCount(); at++) {
                    View child = parts.getChildAt(at);
                    if (child instanceof ImageView) circle((ImageView) child, on, dark);
                }
            }
        }
        for (String name : SPINNERS) {
            for (View spinner : ExpressiveLook.all(root, name)) {
                if (!(spinner instanceof ProgressBar)) continue;
                lay(spinner, on, () -> new Loading(Colors.primaryContainer(dark),
                        Colors.onPrimaryContainer(dark)));
            }
        }
        for (View bar : ExpressiveLook.all(root, PAGE_LOADING)) {
            if (!(bar instanceof ProgressBar)) continue;
            lay(bar, on && ExpressiveConfig.wavy, () -> new WavyLine((ProgressBar) bar, density,
                    Colors.primary(dark), Colors.withAlpha(Colors.primary(dark), 0x40)));
            tall(bar, over.containsKey(bar), density);
        }
        boolean wavy = on && ExpressiveConfig.wavy;
        for (View ring : ExpressiveLook.all(root, DOWNLOADING)) {
            if (!(ring instanceof ProgressBar)) continue;
            lay(ring, wavy, () -> new WavyRing((ProgressBar) ring, density,
                    Colors.primary(true), Colors.withAlpha(0xFFFFFFFF, 0x40)));
        }
    }

    private static void circle(ImageView circle, boolean on, boolean dark) {
        Drawable now = circle.getDrawable();
        if (on) {
            if (now instanceof Loading) return;
            if (!circles.containsKey(circle)) {
                circles.put(circle, now);
                circle.addOnAttachStateChangeListener(detachCircle);
            }
            circle.setImageDrawable(new Loading(Colors.primaryContainer(dark),
                    Colors.onPrimaryContainer(dark)));
        } else if (circles.containsKey(circle)) {
            circle.setImageDrawable(circles.remove(circle));
            circle.removeOnAttachStateChangeListener(detachCircle);
        }
    }

    private static final View.OnAttachStateChangeListener detachCircle =
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {}
                @Override public void onViewDetachedFromWindow(View view) {
                    circle((ImageView) view, false, false);
                }
            };

    /** A page's loading bar's own height, kept while it is tall enough for a wave. */
    private static final Map<View, Integer> heights =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    private static void tall(View bar, boolean on, float density) {
        ViewGroup.LayoutParams at = bar.getLayoutParams();
        if (at == null) return;
        if (on) {
            int wanted = Math.round(8 * density);
            if (at.height == wanted) return;
            if (!heights.containsKey(bar)) heights.put(bar, at.height);
            at.height = wanted;
            bar.setLayoutParams(at);
        } else if (heights.containsKey(bar)) {
            at.height = heights.remove(bar);
            bar.setLayoutParams(at);
        }
    }

    /** A plain spinner's own tints, kept while ours is laid over it. */
    private static final Map<View, android.content.res.ColorStateList[]> tints =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    /**
     * Hides or gives back a plain spinner's own drawing under the one laid over it. Material's
     * are cleared through their colors below; a framework one is made clear through its tints.
     */
    private static void showOwn(View spinner, boolean show) {
        if (!(spinner instanceof ProgressBar) || spinner instanceof
                com.google.android.material.progressindicator.BaseProgressIndicator) return;
        ProgressBar bar = (ProgressBar) spinner;
        if (show) {
            android.content.res.ColorStateList[] had = tints.remove(bar);
            if (had == null) return;
            bar.setIndeterminateTintList(had[0]);
            bar.setProgressTintList(had[1]);
            bar.setProgressBackgroundTintList(had[2]);
            bar.setSecondaryProgressTintList(had[3]);
            return;
        }
        if (!tints.containsKey(bar)) {
            tints.put(bar, new android.content.res.ColorStateList[] {bar.getIndeterminateTintList(),
                    bar.getProgressTintList(), bar.getProgressBackgroundTintList(),
                    bar.getSecondaryProgressTintList()});
        }
        android.content.res.ColorStateList clear = android.content.res.ColorStateList.valueOf(0);
        bar.setIndeterminateTintList(clear);
        bar.setProgressTintList(clear);
        bar.setProgressBackgroundTintList(clear);
        bar.setSecondaryProgressTintList(clear);
    }

    // The legacy Material build has no public track-color getter. Read the exact spec fields
    // verified in Sync's base APK before touching either color. If another build differs,
    // retain its original indicator rather than risk a permanently transparent one.
    private static final Map<View, MaterialColors> materialColors =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();
    private static final class MaterialColors {
        final int[] indicator;
        final int track;
        MaterialColors(BaseProgressIndicator bar) throws ReflectiveOperationException {
            java.lang.reflect.Field field = BaseProgressIndicator.class.getDeclaredField("a");
            field.setAccessible(true);
            Object spec = field.get(bar);
            Class<?> type = field.getType();
            indicator = ((int[]) type.getField("c").get(spec)).clone();
            track = type.getField("d").getInt(spec);
        }
        void restore(BaseProgressIndicator bar) {
            bar.s(indicator);
            bar.u(track);
        }
    }

    private static boolean hideOwn(View view) {
        try {
            if (view instanceof BaseProgressIndicator) {
                BaseProgressIndicator bar = (BaseProgressIndicator) view;
                materialColors.put(view, new MaterialColors(bar));
                bar.s(0);
                bar.u(0);
            } else {
                showOwn(view, false);
            }
            return true;
        } catch (Throwable ex) {
            restoreOwn(view);
            Logger.printInfo(() -> "expressive: could not clear a spinner's colors: " + ex);
            return false;
        }
    }

    private static void restoreOwn(View view) {
        try {
            MaterialColors saved = materialColors.remove(view);
            if (saved != null) saved.restore((BaseProgressIndicator) view);
            showOwn(view, true);
        } catch (Throwable ex) {
            Logger.printInfo(() -> "expressive: could not restore a spinner's colors: " + ex);
        }
    }

    private static final View.OnAttachStateChangeListener detachSpinner =
            new View.OnAttachStateChangeListener() {
                @Override public void onViewAttachedToWindow(View view) {}
                @Override public void onViewDetachedFromWindow(View view) {
                    remove(view);
                    tall(view, false, 0);
                }
            };

    private static void remove(View spinner) {
        Drawable laid = over.remove(spinner);
        if (laid != null) spinner.getOverlay().remove(laid);
        restoreOwn(spinner);
        spinner.removeOnAttachStateChangeListener(detachSpinner);
    }

    private interface Making {
        Drawable make();
    }

    private static void lay(View spinner, boolean on, Making making) {
        Drawable laid = over.get(spinner);
        if (!on) {
            remove(spinner);
            return;
        }
        if (laid == null) {
            laid = making.make();
            if (!hideOwn(spinner)) {
                tall(spinner, false, 0);
                return;
            }
            try {
                spinner.getOverlay().add(laid);
                over.put(spinner, laid);
                spinner.addOnAttachStateChangeListener(detachSpinner);
            } catch (Throwable ex) {
                spinner.getOverlay().remove(laid);
                restoreOwn(spinner);
                tall(spinner, false, 0);
                return;
            }
        }
        if (laid.getBounds().width() != spinner.getWidth()
                || laid.getBounds().height() != spinner.getHeight()) {
            laid.setBounds(0, 0, spinner.getWidth(), spinner.getHeight());
        }
    }

    // Dialogs and sheets are separate windows. Watch their layout, not every animation
    // frame, so spinners that arrive after opening are dressed without walking the tree
    // each time the indicator animates. A cheap pre-draw check handles option changes.
    private static final Map<View, Boolean> watched =
            new app.morphe.extension.syncforreddit.ui.ScreenMap<>();

    static void watch(View root, boolean forceDark) {
        if (watched.containsKey(root)) return;
        watched.put(root, true);
        class Watch implements View.OnAttachStateChangeListener,
                ViewTreeObserver.OnGlobalLayoutListener, ViewTreeObserver.OnPreDrawListener {
            ViewTreeObserver observer;
            boolean on, wavy, dark;
            void update(boolean layout) {
                boolean enabled = ExpressiveConfig.styled() && ExpressiveConfig.loading;
                boolean wave = enabled && ExpressiveConfig.wavy;
                boolean night = forceDark || ExpressiveLook.dark();
                if (!layout && enabled == on && wave == wavy && night == dark) return;
                try {
                    if (on && dark != night) dress(root, false, dark, 0);
                    on = enabled;
                    wavy = wave;
                    dark = night;
                    if (enabled || !nothingWorn())
                        dress(root, enabled, night, root.getResources().getDisplayMetrics().density);
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "expressive: could not dress window spinners: " + ex);
                }
            }
            @Override public void onGlobalLayout() { update(true); }
            @Override public boolean onPreDraw() { update(false); return true; }
            @Override public void onViewAttachedToWindow(View view) {
                observer = view.getViewTreeObserver();
                observer.addOnGlobalLayoutListener(this);
                observer.addOnPreDrawListener(this);
                update(true);
            }
            @Override public void onViewDetachedFromWindow(View view) {
                if (observer != null && observer.isAlive()) {
                    observer.removeOnGlobalLayoutListener(this);
                    observer.removeOnPreDrawListener(this);
                }
                observer = null;
                try {
                    dress(root, false, dark, 0);
                } catch (Throwable ex) {
                    Logger.printInfo(() -> "expressive: could not restore window spinners: " + ex);
                }
                watched.remove(root);
                view.removeOnAttachStateChangeListener(this);
            }
        }
        Watch listener = new Watch();
        root.addOnAttachStateChangeListener(listener);
        if (root.isAttachedToWindow()) listener.onViewAttachedToWindow(root);
    }
}
