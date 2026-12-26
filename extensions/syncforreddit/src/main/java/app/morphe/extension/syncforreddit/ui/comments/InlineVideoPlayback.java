/*
 * Native inline-player approach adapted from IMXEren/mix-patches (GPLv3).
 * See CREDITS.md and notices/mix-patches-dev/NOTICE for upstream terms.
 */
package app.morphe.extension.syncforreddit.ui.comments;

import android.content.Context;
import android.graphics.Rect;
import android.os.Looper;
import android.text.Layout;
import android.text.Spanned;
import android.view.Gravity;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;
import android.widget.Toast;

import java.lang.ref.WeakReference;
import java.util.Collections;
import java.util.Map;
import java.util.WeakHashMap;

import app.mix.extension.syncforreddit.media.video.RedditVideoLinkExtension;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Opt-in, tap-to-play use of Sync's existing feed player. The existing renderer owns
 * geometry, posters and link spans. No parallel decoder, cache, HTML parser or row wrapper.
 * Only one player can be active, and only while its exact original span is visible.
 */
public final class InlineVideoPlayback {
    static final String SETTING = "sync_up_inline_video_playback";
    private static final Map<mb.d, Target> targets =
            Collections.synchronizedMap(new WeakHashMap<>());
    private static Session active;

    private InlineVideoPlayback() {}
    public static boolean included() { return false; } // Set only after all native hooks match.

    private static boolean enabled() {
        return included() && InlineCommentMediaPatch.inlineEverything()
                && SyncUpSettings.flag(SETTING, false);
    }

    private static final class Target {
        final WeakReference<nb.c> span;
        final String original, source;
        boolean failed;
        Target(nb.c span, String original, String source) {
            this.span = new WeakReference<>(span);
            this.original = original;
            this.source = source;
        }
    }

    static void mark(mb.d link, nb.c span, String original) {
        if (!included()) return;
        String path = RedditVideoLinkExtension.videoPath(original);
        if (path == null) path = RedditVideoLinkExtension.playerPath(original);
        String source = path == null ? VideoPosters.imgurPlaybackSource(original)
                : RedditVideoLinkExtension.hlsUrl(path);
        if (source != null) targets.put(link, new Target(span, original, source));
    }

    /** Only the exact link span created by our existing renderer can consume a tap. */
    public static boolean click(mb.d link, View from) {
        if (!(from instanceof TextView) || Looper.myLooper() != Looper.getMainLooper()) return false;
        Session session = null;
        try {
            if (!enabled()) return false;
            Target target = targets.get(link);
            if (target == null || target.failed) return false;
            TextView text = (TextView) from;
            nb.c span = target.span.get();
            if (span == null || !contains(text, link, span)) return false;
            View content = text.getRootView().findViewById(android.R.id.content);
            if (!(content instanceof FrameLayout)) return false;
            FrameLayout root = (FrameLayout) content;
            Rect bounds = bounds(text, span, root);
            // Tiny thumbnails and partially clipped tiles keep Sync's ordinary link behavior.
            int minimum = Math.round(100 * text.getResources().getDisplayMetrics().density);
            if (bounds == null || bounds.width() < minimum || bounds.height() < minimum) return false;
            if (active != null) {
                boolean same = active.link == link && active.text == text;
                active.close();
                if (same) return true;
            }
            session = new Session(text, root, link, span, target, bounds);
            active = session;
            session.open();
            return true;
        } catch (RuntimeException | LinkageError error) {
            if (session != null) session.close();
            return false;
        }
    }

    private static boolean contains(TextView text, mb.d link, nb.c span) {
        CharSequence value = text.getText();
        if (!(value instanceof Spanned)) return false;
        Spanned marked = (Spanned) value;
        int start = marked.getSpanStart(span), end = marked.getSpanEnd(span);
        return start >= 0 && end > start && marked.getSpanStart(link) == start
                && marked.getSpanEnd(link) == end;
    }

    /** Layout coordinates, translated into the current content root; never resize the text row. */
    private static Rect bounds(TextView text, nb.c span, FrameLayout root) {
        if (!text.isAttachedToWindow() || !text.isShown() || !text.hasWindowFocus()
                || !root.isAttachedToWindow() || text.getWindowToken() != root.getWindowToken()) return null;
        Layout layout = text.getLayout();
        if (layout == null || !(text.getText() instanceof Spanned)) return null;
        int start = ((Spanned) text.getText()).getSpanStart(span);
        if (start < 0 || start >= layout.getText().length()) return null;
        int line = layout.getLineForOffset(start);
        if (layout.getParagraphDirection(line) != Layout.DIR_LEFT_TO_RIGHT || layout.isRtlCharAt(start))
            return null;
        Rect tile = InlineCommentMediaPatch.videoBounds(span,
                layout.getPrimaryHorizontal(start), layout.getLineBaseline(line));
        if (tile == null || tile.isEmpty()) return null;
        tile.offset(text.getTotalPaddingLeft(), text.getTotalPaddingTop());
        Rect visible = new Rect();
        if (!text.getLocalVisibleRect(visible) || !visible.contains(tile)) return null;
        int[] textLocation = new int[2], rootLocation = new int[2];
        text.getLocationInWindow(textLocation);
        root.getLocationInWindow(rootLocation);
        tile.offset(textLocation[0] - rootLocation[0] - text.getScrollX(),
                textLocation[1] - rootLocation[1] - text.getScrollY());
        if (tile.left < root.getPaddingLeft() || tile.top < root.getPaddingTop()
                || tile.right > root.getWidth() - root.getPaddingRight()
                || tile.bottom > root.getHeight() - root.getPaddingBottom()) return null;
        return tile;
    }

    // These bridges are populated only on the verified SimpleExoPlayerTextureView layout.
    public static View createNative(Context context) { throw new UnsupportedOperationException(); }
    public static void playNative(View player, String source) { throw new UnsupportedOperationException(); }
    public static void releaseNative(View player) { throw new UnsupportedOperationException(); }

    /** Skip the feed player's global OkHttp cancelAll only for the current inline instance. */
    public static boolean owns(View player) { return active != null && active.player == player; }

    public static void frameReady(View player) {
        if (owns(player)) {
            active.ready = true;
            active.text.removeCallbacks(active.timeout);
        }
    }

    public static void playerError(View player) {
        if (!owns(player)) return;
        Session current = active;
        // Do not release ExoPlayer from inside its own error callback.
        current.text.post(() -> { if (active == current) current.fail(); });
    }

    /** Fit both axes; stock feed players only size the width from their height. */
    public static boolean fit(View player, Object size) {
        if (!owns(player) || size == null) return false;
        try {
            if (!(size instanceof com.google.android.exoplayer2.video.VideoSize)) return false;
            com.google.android.exoplayer2.video.VideoSize video =
                    (com.google.android.exoplayer2.video.VideoSize) size;
            int width = video.width, height = video.height;
            SurfaceView surface = surfaceOf(player);
            if (surface == null || width <= 0 || height <= 0) return false;
            ViewGroup.LayoutParams raw = surface.getLayoutParams();
            if (!(raw instanceof FrameLayout.LayoutParams)) return false;
            FrameLayout.LayoutParams params = (FrameLayout.LayoutParams) raw;
            float scale = Math.min(active.width / (float) width, active.height / (float) height);
            int fittedWidth = Math.max(1, Math.round(width * scale));
            int fittedHeight = Math.max(1, Math.round(height * scale));
            if (params.width != fittedWidth || params.height != fittedHeight || params.gravity != Gravity.CENTER) {
                params.width = fittedWidth;
                params.height = fittedHeight;
                params.gravity = Gravity.CENTER;
                surface.setLayoutParams(params);
            }
            return true;
        } catch (RuntimeException | LinkageError ignored) {
            return false;
        }
    }

    private static SurfaceView surfaceOf(View view) {
        if (view instanceof SurfaceView) return (SurfaceView) view;
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                SurfaceView surface = surfaceOf(group.getChildAt(i));
                if (surface != null) return surface;
            }
        }
        return null;
    }

    private static final class Session implements ViewTreeObserver.OnPreDrawListener,
            ViewTreeObserver.OnWindowFocusChangeListener, View.OnAttachStateChangeListener {
        final TextView text;
        final FrameLayout root, overlay;
        final mb.d link;
        final nb.c span;
        final Target target;
        final int width, height;
        final ViewTreeObserver observer;
        View player;
        boolean ready, closed, starting;
        final Runnable timeout = () -> { if (!closed && !ready) fail(); };

        Session(TextView text, FrameLayout root, mb.d link, nb.c span, Target target, Rect bounds) {
            this.text = text; this.root = root; this.link = link; this.span = span; this.target = target;
            width = bounds.width(); height = bounds.height();
            overlay = new FrameLayout(text.getContext());
            overlay.setClipChildren(true);
            overlay.setClipToPadding(true);
            observer = text.getViewTreeObserver();
            position(bounds);
        }

        void open() {
            player = createNative(text.getContext());
            player.setAlpha(0f); // Sync's first-frame animation reveals the player.
            overlay.addView(player, new FrameLayout.LayoutParams(-1, -1));
            addControl("×", "Close inline video", Gravity.RIGHT, this::close);
            addControl("Open", "Open in Sync player", Gravity.LEFT, () -> {
                close();
                if (text.isAttachedToWindow() && contains(text, link, span))
                    new mb.d(target.original).onClick(text); // Unregistered link bypasses inline tap hook.
            });
            root.addView(overlay, new FrameLayout.LayoutParams(width, height, Gravity.TOP | Gravity.LEFT));
            text.addOnAttachStateChangeListener(this);
            root.addOnAttachStateChangeListener(this);
            observer.addOnPreDrawListener(this);
            observer.addOnWindowFocusChangeListener(this);
            // The first pre-draw after measurement schedules playback. Starting from
            // addView/post alone could give the native video-size callback a zero-height player.
            text.postDelayed(timeout, 15000);
        }

        void addControl(String label, String description, int gravity, Runnable action) {
            TextView button = new TextView(text.getContext());
            button.setText(label);
            button.setContentDescription(description);
            button.setTextColor(0xffffffff);
            button.setBackgroundColor(0xc9222222);
            button.setGravity(Gravity.CENTER);
            int dp = Math.round(40 * text.getResources().getDisplayMetrics().density);
            button.setMinWidth(dp);
            button.setMinHeight(dp);
            button.setOnClickListener(v -> action.run());
            overlay.addView(button, new FrameLayout.LayoutParams(-2, dp, Gravity.TOP | gravity));
        }

        void position(Rect rect) {
            overlay.setTranslationX(rect.left - root.getPaddingLeft());
            overlay.setTranslationY(rect.top - root.getPaddingTop());
        }

        boolean valid() {
            return !closed && enabled() && contains(text, link, span);
        }

        @Override public boolean onPreDraw() {
            try {
                Rect rect = valid() ? bounds(text, span, root) : null;
                if (rect == null || rect.width() != width || rect.height() != height) {
                    // Release outside the current draw traversal, but hide immediately.
                    overlay.setVisibility(View.INVISIBLE);
                    text.post(this::close);
                } else {
                    position(rect);
                    if (!starting && player != null && player.getWidth() > 0 && player.getHeight() > 0) {
                        starting = true;
                        text.post(() -> {
                            if (closed) return;
                            try {
                                if (!valid() || bounds(text, span, root) == null) { close(); return; }
                                playNative(player, target.source);
                            } catch (RuntimeException | LinkageError ignored) { fail(); }
                        });
                    }
                }
            } catch (RuntimeException | LinkageError ignored) {
                overlay.setVisibility(View.INVISIBLE);
                text.post(this::close);
            }
            return true;
        }

        @Override public void onWindowFocusChanged(boolean focused) { if (!focused) close(); }
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { close(); }

        void fail() {
            if (closed) return;
            target.failed = true;
            close();
            if (text.isAttachedToWindow() && text.hasWindowFocus())
                Toast.makeText(text.getContext(), "Inline video unavailable. Tap again to open the player.",
                        Toast.LENGTH_SHORT).show();
        }

        void close() {
            if (closed) return;
            closed = true;
            if (active == this) active = null;
            text.removeCallbacks(timeout);
            text.removeOnAttachStateChangeListener(this);
            root.removeOnAttachStateChangeListener(this);
            if (observer.isAlive()) {
                observer.removeOnPreDrawListener(this);
                observer.removeOnWindowFocusChangeListener(this);
            }
            try { if (player != null) releaseNative(player); }
            catch (RuntimeException | LinkageError ignored) {}
            finally {
                if (overlay.getParent() == root) root.removeView(overlay);
                overlay.removeAllViews();
            }
        }
    }
}
