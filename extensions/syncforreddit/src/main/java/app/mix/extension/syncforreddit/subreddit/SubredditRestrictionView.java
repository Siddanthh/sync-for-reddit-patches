/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 * See included NOTICE for GPLv3 §7(b) and §7(c) terms.
 */
package app.mix.extension.syncforreddit.subreddit;

import android.database.Cursor;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.widget.FrameLayout;
import android.widget.TextView;
import com.android.volley.VolleyError;
import org.json.JSONObject;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.Map;
import java.util.WeakHashMap;
import app.mix.extension.syncforreddit.SyncTheme;
import app.mix.extension.syncforreddit.restore.DeletedContentInterceptor;

/** A non-interactive text notice over an empty feed; never hide live or recovered posts. */
public final class SubredditRestrictionView {
    private static final Map<View, WeakReference<Notice>> notices = new WeakHashMap<>();

    private SubredditRestrictionView() {}

    public static boolean show(View posts, Cursor cursor, VolleyError error) {
        if (posts == null) return false;
        hide(posts);
        if (error == null || error.networkResponse == null || error.networkResponse.data == null
                || error.networkResponse.data.length > 65536 || !posts.isShown()
                || !(posts instanceof ViewGroup)) return false;
        try {
            if (cursor != null && !cursor.isClosed() && cursor.getCount() > 0) return false;
            if (hasRows(posts)) return false;
            JSONObject json = new JSONObject(new String(error.networkResponse.data, StandardCharsets.UTF_8));
            String title = json.optString(SubredditRestrictionInterceptor.TITLE);
            String reason = json.optString(SubredditRestrictionInterceptor.REASON);
            if (title.isEmpty()) return false;
            if ("banned".equals(json.optString("reason")) && error.networkResponse.headers != null) {
                for (String name : error.networkResponse.headers.keySet()) {
                    if (DeletedContentInterceptor.UNRECOVERED_HEADER.equalsIgnoreCase(name)) {
                        reason = "Archived posts are unavailable right now.";
                        break;
                    }
                }
            }
            if (!(posts.getParent() instanceof FrameLayout)) {
                // Unfamiliar container: report the reason with Sync's own message UI
                // rather than inserting a view into an unknown layout.
                gb.p.d(title + (reason.isEmpty() ? "" : ": " + reason));
                return true;
            }
            TextView text = new TextView(posts.getContext());
            text.setText(title + (reason.isEmpty() ? "" : "\n\n" + reason));
            text.setTextSize(16);
            text.setGravity(Gravity.CENTER);
            text.setTextColor(SyncTheme.text(posts.getContext(), false));
            text.setBackgroundColor(SyncTheme.background());
            int padding = Math.round(24 * posts.getResources().getDisplayMetrics().density);
            text.setPadding(padding, padding, padding, padding);
            text.setMaxLines(12);
            text.setEllipsize(android.text.TextUtils.TruncateAt.END);
            text.setClickable(false);
            text.setFocusable(false);
            FrameLayout parent = (FrameLayout) posts.getParent();
            Notice notice = new Notice(posts, parent, text);
            notices.put(posts, new WeakReference<>(notice));
            notice.attach();
            return true;
        } catch (RuntimeException | LinkageError ignored) {
            hide(posts);
            return false;
        }
    }

    private static boolean hasRows(View posts) {
        ViewGroup group = (ViewGroup) posts;
        for (int i = 0; i < group.getChildCount(); i++) {
            View child = group.getChildAt(i);
            if (child instanceof androidx.recyclerview.widget.RecyclerView
                    && ((ViewGroup) child).getChildCount() > 0) return true;
        }
        return false;
    }

    public static void hide(View posts) {
        if (posts == null) return;
        WeakReference<Notice> ref = notices.remove(posts);
        Notice notice = ref == null ? null : ref.get();
        if (notice != null) notice.remove();
    }

    private static final class Notice implements View.OnAttachStateChangeListener, ViewTreeObserver.OnPreDrawListener {
        final View feed;
        final FrameLayout parent;
        final TextView text;
        ViewTreeObserver registered;

        Notice(View feed, FrameLayout parent, TextView text) {
            this.feed = feed;
            this.parent = parent;
            this.text = text;
        }

        void attach() {
            parent.addView(text, new FrameLayout.LayoutParams(
                    ViewGroup.LayoutParams.MATCH_PARENT, ViewGroup.LayoutParams.WRAP_CONTENT, Gravity.CENTER));
            feed.addOnAttachStateChangeListener(this);
            registered = feed.getViewTreeObserver();
            registered.addOnPreDrawListener(this);
        }

        void remove() {
            feed.removeOnAttachStateChangeListener(this);
            if (registered != null && registered.isAlive()) registered.removeOnPreDrawListener(this);
            if (text.getParent() == parent) parent.removeView(text);
        }

        @Override public boolean onPreDraw() {
            if (feed.getParent() != parent || hasRows(feed)) {
                hide(feed);
            } else {
                text.setVisibility(feed.isShown() ? View.VISIBLE : View.GONE);
            }
            return true;
        }
        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { hide(feed); }
    }
}
