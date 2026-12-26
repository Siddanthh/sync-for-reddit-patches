package app.morphe.extension.syncforreddit.ui.comments;

import android.animation.ValueAnimator;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.ColorFilter;
import android.graphics.PixelFormat;
import android.graphics.Rect;
import android.graphics.drawable.Drawable;
import android.os.Build;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import androidx.annotation.NonNull;
import androidx.recyclerview.widget.RecyclerView;
import com.laurencedawson.reddit_sync.singleton.SettingsSingleton;

import java.util.ArrayList;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

/**
 * Adapted from RashKash103/sync-up, CollapseSnapshot at a08ec781.
 * Keep the departing parent body visible only in the gaps during a native fold.
 * One bounded bitmap, no view or adapter mutations, and an independent cleanup timeout.
 */
public final class CollapseSnapshot {
    private static final int MAX_PIXELS = 2_000_000;
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static Curtain active;

    private CollapseSnapshot() {}

    public static void collapsing(View view) {
        try {
            if (active != null) active.finish();
            if (!(view instanceof RecyclerView) || !view.isAttachedToWindow()
                    || !view.isShown() || !SettingsSingleton.x().collapseParent
                    || (Build.VERSION.SDK_INT >= 26 && !ValueAnimator.areAnimatorsEnabled())) return;
            RecyclerView list = (RecyclerView) view;
            int width = list.getWidth(), height = list.getHeight();
            if (width <= 0 || height <= 0) return;
            RecyclerView.h adapter = list.e0();
            RecyclerView.p layout = list.r0();
            if (adapter == null || layout == null) return;
            Map<View, Row> rows = new IdentityHashMap<>();
            for (int i = 0; i < list.getChildCount(); i++) {
                View row = list.getChildAt(i);
                long id = idFor(adapter, layout, row);
                if (id != -1 && row.isShown()) rows.put(row, new Row(id, topOf(row)));
            }
            if (rows.size() < 2) return;
            float scale = Math.min(1f, (float) Math.sqrt(MAX_PIXELS / ((double) width * height)));
            Bitmap bitmap = Bitmap.createBitmap(Math.max(1, (int) (width * scale)),
                    Math.max(1, (int) (height * scale)), Bitmap.Config.ARGB_8888);
            Canvas capture = new Canvas(bitmap);
            capture.scale((float) bitmap.getWidth() / width, (float) bitmap.getHeight() / height);
            list.draw(capture);
            active = new Curtain(list, bitmap, adapter, layout, rows);
            active.start();
        } catch (RuntimeException | LinkageError | OutOfMemoryError ignored) {
            if (active != null) active.finish();
            // A software snapshot is optional (e.g. a hardware-only media bitmap).
        }
    }

    private static int topOf(View row) { return Math.round(row.getTop() + row.getTranslationY()); }

    private static long idFor(RecyclerView.h adapter, RecyclerView.p layout, View row) {
        int position = layout.n0(row);
        return position < 0 || position >= adapter.n() ? -1 : adapter.o(position);
    }

    private static final class Row {
        final long id;
        final int top;
        Row(long id, int top) { this.id = id; this.top = top; }
    }

    private static final class Curtain extends Drawable
            implements ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final RecyclerView list;
        final RecyclerView.h adapter;
        final RecyclerView.p layout;
        final Map<View, Row> rows;
        final long until;
        final int width, height;
        final List<Rect> gaps = new ArrayList<>();
        final List<Integer> shifts = new ArrayList<>();
        final Runnable timeout = this::finish;
        Bitmap picture;
        ViewTreeObserver observer;
        boolean done;

        Curtain(RecyclerView list, Bitmap picture, RecyclerView.h adapter,
                RecyclerView.p layout, Map<View, Row> rows) {
            this.list = list;
            this.picture = picture;
            this.adapter = adapter;
            this.layout = layout;
            this.rows = rows;
            width = list.getWidth();
            height = list.getHeight();
            float scale = Build.VERSION.SDK_INT >= 33 ? ValueAnimator.getDurationScale() : 1f;
            until = SystemClock.uptimeMillis() + Math.min(1800L, (long) (540 * Math.max(1f, scale)) + 150L);
            setBounds(0, 0, width, height);
        }

        void start() {
            list.getOverlay().add(this);
            observer = list.getViewTreeObserver();
            observer.addOnPreDrawListener(this);
            list.addOnAttachStateChangeListener(this);
            MAIN.postAtTime(timeout, until);
        }

        @Override public boolean onPreDraw() {
            try {
                if (done || SystemClock.uptimeMillis() >= until || !list.isShown()
                        || list.getWidth() != width || list.getHeight() != height
                        || list.e0() != adapter || list.r0() != layout) {
                    finish();
                    return true;
                }
                boolean hadGaps = !gaps.isEmpty();
                gaps.clear();
                shifts.clear();
                List<int[]> drawn = new ArrayList<>();
                for (int i = 0; i < list.getChildCount(); i++) {
                    View row = list.getChildAt(i);
                    if (row.getVisibility() != View.VISIBLE || row.getAlpha() < 0.05f) continue;
                    int whole = topOf(row), top = whole, bottom = whole + row.getHeight();
                    Rect clip = row.getClipBounds();
                    if (clip != null) { bottom = whole + clip.bottom; top = whole + clip.top; }
                    Row before = rows.get(row);
                    int movement = before == null || clip != null || before.id != idFor(adapter, layout, row)
                            ? Integer.MIN_VALUE : whole - before.top;
                    if (bottom > top) drawn.add(new int[] {top, bottom, movement});
                }
                java.util.Collections.sort(drawn, (a, b) -> Integer.compare(a[0], b[0]));
                int reach = Integer.MIN_VALUE;
                for (int[] span : drawn) {
                    int top = Math.max(0, reach), bottom = Math.min(height, span[0]);
                    // Only fill gaps above a surviving row moving upwards in a collapse.
                    if (reach != Integer.MIN_VALUE && bottom > top
                            && span[2] != Integer.MIN_VALUE && span[2] <= 0) {
                        gaps.add(new Rect(0, top, width, bottom));
                        shifts.add(span[2]);
                    }
                    reach = Math.max(reach, span[1]);
                }
                if (hadGaps || !gaps.isEmpty()) {
                    invalidateSelf();
                    list.invalidate();
                }
            } catch (RuntimeException | LinkageError ignored) {
                finish();
            }
            return true;
        }

        void finish() {
            if (done) return;
            done = true;
            MAIN.removeCallbacks(timeout);
            try {
                if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
                list.removeOnAttachStateChangeListener(this);
                list.getOverlay().remove(this);
            } catch (RuntimeException ignored) {
                // An already-destroyed window must not keep the snapshot alive.
            }
            rows.clear();
            gaps.clear();
            shifts.clear();
            picture = null; // No premature recycle while the render thread may still reference it.
            if (active == this) active = null;
        }

        @Override public void draw(@NonNull Canvas canvas) {
            if (done || picture == null) return;
            for (int i = 0; i < gaps.size(); i++) {
                int shift = shifts.get(i);
                canvas.save();
                canvas.clipRect(gaps.get(i));
                canvas.drawBitmap(picture, null, new Rect(0, shift, width, height + shift), null);
                canvas.restore();
            }
        }
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { finish(); }
        @Override public void setAlpha(int alpha) {}
        @Override public void setColorFilter(ColorFilter filter) {}
        @Override public int getOpacity() { return PixelFormat.TRANSLUCENT; }
    }
}
