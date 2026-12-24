package app.syncpatches.predictiveback;

import android.app.Activity;
import android.view.KeyEvent;
import android.window.OnBackInvokedCallback;
import android.window.OnBackAnimationCallback;
import android.window.BackEvent;
import android.view.View;
import android.window.OnBackInvokedDispatcher;

/**
 * Registers the back callback that replays the app's own back handling from
 * {@code MainActivity.onKeyUp}: dismiss panels, reset the home feed, close the
 * drawer, and - with the "Exit on single back press" patch applied - finish
 * the app on the first back at the root screen.
 *
 * The callback is ONLY registered when MainActivity actually has in-app back
 * state (drawer, panel, feed switch) to consume. At the root screen no
 * callback is registered, which hands the gesture to the system: it plays its
 * native predictive back-to-home transition and finishes the app on commit.
 * No custom animation is drawn anywhere; the system's own animations and the
 * app's own transitions provide the visuals.
 */
final class BackCallbackHelper {
    private static Activity registeredActivity;
    private static OnBackInvokedCallback registeredCallback;

    private BackCallbackHelper() {
    }

    /**
     * Registers the callback on MainActivity, replacing any previous
     * registration (also one on a stale instance of a recreated MainActivity).
     * A no-op when this exact instance already owns the callback, so repeated
     * probes from hooks or settle re-checks cannot churn the window's
     * OnBackInvokedCallbackInfo (every rebind pushes a new top callback to
     * the system).
     */
    static void register(Activity activity) {
        if (isRegisteredFor(activity)) {
            return;
        }
        unregisterAny();

        OnBackInvokedCallback callback = new OnBackAnimationCallback() {
            private View moving;
            private float scaleX, scaleY, alpha, pivotX, pivotY;

            @Override
            public void onBackStarted(BackEvent event) {
                restore();
                if (!insideAnimationEnabled() || !MainActivityState.swapsInside(activity)) return;
                View root = activity.findViewById(android.R.id.content);
                if (root == null || root.getWidth() == 0 || root.getHeight() == 0) return;
                moving = root;
                scaleX = root.getScaleX();
                scaleY = root.getScaleY();
                alpha = root.getAlpha();
                pivotX = root.getPivotX();
                pivotY = root.getPivotY();
                root.setPivotX(root.getWidth() / 2f);
                root.setPivotY(root.getHeight() / 2f);
            }

            @Override
            public void onBackProgressed(BackEvent event) {
                if (moving == null) return;
                float progress = Math.max(0f, Math.min(1f, event.getProgress()));
                moving.setScaleX(scaleX * (1f - 0.08f * progress));
                moving.setScaleY(scaleY * (1f - 0.08f * progress));
                moving.setAlpha(alpha * (1f - 0.18f * progress));
            }

            @Override
            public void onBackCancelled() {
                restore();
            }

            private void restore() {
                if (moving == null) return;
                moving.setScaleX(scaleX);
                moving.setScaleY(scaleY);
                moving.setAlpha(alpha);
                moving.setPivotX(pivotX);
                moving.setPivotY(pivotY);
                moving = null;
            }

            @Override
            public void onBackInvoked() {
                restore();
                try {
                    // Keep the exact native back sequence used by the original coordinator.
                    activity.onKeyUp(KeyEvent.KEYCODE_BACK,
                            new KeyEvent(KeyEvent.ACTION_UP, KeyEvent.KEYCODE_BACK));
                } catch (Throwable ignored) {
                    // A system callback must never crash the app.
                }
                PredictiveBackFix.updateRegistration(activity);
            }
        };

        try {
            activity.getOnBackInvokedDispatcher()
                    .registerOnBackInvokedCallback(OnBackInvokedDispatcher.PRIORITY_DEFAULT, callback);
        } catch (Throwable t) {
            // Swallowed on purpose: stay app-owned rather than crash.
            return;
        }

        registeredActivity = activity;
        registeredCallback = callback;
    }

    private static boolean insideAnimationEnabled() {
        try {
            // The main coordinator is in a separate extension module; no hard class dependency.
            Class<?> settings = Class.forName("app.morphe.extension.syncforreddit.settings.SyncUpSettings");
            return "on".equals(settings.getMethod("word", String.class, String.class)
                    .invoke(null, "sync_up_predictive_back_inside", "off"));
        } catch (Throwable ignored) {
            return false;
        }
    }

    /** Removes any registered callback, whatever activity instance it is on. */
    static void unregisterAny() {
        OnBackInvokedCallback callback = registeredCallback;
        if (callback == null) {
            return;
        }
        try {
            if (callback instanceof OnBackAnimationCallback) ((OnBackAnimationCallback) callback).onBackCancelled();
            registeredActivity.getOnBackInvokedDispatcher()
                    .unregisterOnBackInvokedCallback(callback);
        } catch (Throwable t) {
            // Swallowed on purpose: the removal is retried on the next
            // re-check hook if the callback is still registered.
        }
        registeredCallback = null;
        registeredActivity = null;
    }

    /** Removes the callback only if it is registered on this activity instance. */
    static void unregisterFor(Activity activity) {
        OnBackInvokedCallback callback = registeredCallback;
        if (callback == null || registeredActivity != activity) {
            // Not the activity we registered on (this hook is reachable from
            // BaseActivity.onDestroy for every activity in the app).
            return;
        }
        unregisterAny();
    }

    static boolean isRegisteredFor(Activity activity) {
        return registeredActivity == activity && registeredCallback != null;
    }

    /** The activity the callback is currently registered on, or null. */
    static Activity registeredActivityOf() {
        return registeredCallback == null ? null : registeredActivity;
    }
}
