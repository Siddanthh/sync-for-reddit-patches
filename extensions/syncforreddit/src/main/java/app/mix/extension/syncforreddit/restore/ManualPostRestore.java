/*
 * Copyright 2026 TheLastWallaby, IMXEren, wchill.
 * https://github.com/TheLastWallaby/revanced-redditsync
 * https://gitlab.com/IMXEren/mix-patches
 * https://github.com/wchill/patcheddit
 *
 * See the included NOTICE file for GPLv3 section 7(b) and 7(c) terms.
 */
package app.mix.extension.syncforreddit.restore;

import android.content.ContentValues;
import android.content.Context;
import android.database.sqlite.SQLiteOpenHelper;
import android.os.Handler;
import android.os.Looper;
import android.view.View;
import android.view.ViewGroup;
import android.widget.Toast;

import app.mix.extension.syncforreddit.settings.SyncPreferences;
import app.morphe.extension.syncforreddit.translate.Stored;

import com.laurencedawson.reddit_sync.provider.RedditProvider;
import com.laurencedawson.reddit_sync.ui.views.core.MaterialRow;

import org.json.JSONObject;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.Locale;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Explicit post recovery, using the same records and database guard as automatic recovery. */
public final class ManualPostRestore {
    private static final String TAG = "mix_manual_restore_post";
    private static final int COMMENT_TYPE = 11;
    // All relevant native fields are compared in the same SQLite UPDATE statement.
    private static final String[] EXPECTED = {
            "sync_type", "author", "title", "selftext_raw", "selftext_processed",
            "selftext_processed_preview", "spoiler", "post_author_fullname"
    };
    private static final Set<String> pending = new HashSet<>();
    private static final ThreadPoolExecutor worker = new ThreadPoolExecutor(1, 1, 30,
            TimeUnit.SECONDS, new ArrayBlockingQueue<>(4));
    private static final Handler main = new Handler(Looper.getMainLooper());

    private ManualPostRestore() {}

    /** Bound to the same native menu-binding anchor as the existing archive and filter actions. */
    public static void offer(Object sheet, View root, xa.d post) {
        try {
            if (root == null || post == null || !UndeleteSettings.undeleteEnabled()) return;
            String nativeId = post.U();
            int kind = post.Y0();
            if (bareId(nativeId) == null || !postKind(kind)) return;
            if (root.findViewWithTag(TAG) != null) return;
            Context context = root.getContext();
            int anchorId = context.getResources().getIdentifier("more_external", "id", context.getPackageName());
            View anchor = anchorId == 0 ? null : root.findViewById(anchorId);
            if (anchor == null || !(anchor.getParent() instanceof ViewGroup)) return;
            ViewGroup parent = (ViewGroup) anchor.getParent();
            MaterialRow row = new MaterialRow(context);
            row.setTag(TAG);
            row.k("Restore post");
            int icon = context.getResources().getIdentifier("outline_restore_24", "drawable", context.getPackageName());
            if (icon != 0) row.d(icon);
            row.setOnClickListener(view -> start(sheet, context, post));
            parent.addView(row, parent.indexOfChild(anchor) + 1);
        } catch (RuntimeException | LinkageError ignored) {
            // An unexpected menu layout must not keep the native sheet from opening.
        }
    }

    // Native post presentation types precede the comment type (11).
    private static boolean postKind(int kind) {
        return kind >= 0 && kind < COMMENT_TYPE;
    }

    private static String bareId(String id) {
        if (id == null) return null;
        String bare = id.startsWith("t3_") ? id.substring(3) : id;
        return bare.matches("[a-z0-9]{1,13}") ? bare : null;
    }

    private static void start(Object sheet, Context context, xa.d post) {
        Context application = context.getApplicationContext();
        Context app = application == null ? context : application;
        try {
            if (!UndeleteSettings.undeleteEnabled()) return;
            String nativeId = post.U();
            String id = bareId(nativeId);
            if (id == null) return;
            ContentValues snapshot = new ContentValues(post.c1());
            Integer kind = snapshot.getAsInteger("sync_type");
            if (!nativeId.equals(snapshot.getAsString("_id")) || kind == null
                    || kind != post.Y0() || !postKind(kind)) return;
            for (String column : EXPECTED) {
                if (!snapshot.containsKey(column)) {
                    toast(app, "Post recovery unavailable for this row.");
                    return;
                }
            }
            if (!missing(snapshot.getAsString("author")) && !missing(snapshot.getAsString("title"))
                    && !bodyMissing(snapshot)) {
                toast(app, "This post has no missing text or author to restore.");
                return;
            }
            String account = SyncPreferences.preferenceName();
            synchronized (pending) {
                if (!pending.add(id)) {
                    toast(app, "This post is already being restored.");
                    return;
                }
            }
            try {
                worker.execute(() -> recover(app, id, nativeId, snapshot, account));
            } catch (RejectedExecutionException busy) {
                synchronized (pending) { pending.remove(id); }
                toast(app, "Post recovery is busy. Try again shortly.");
                return;
            }
            toast(app, "Restoring post from Arctic Shift...");
            // The row still works if dismiss is unavailable on another Sync layout.
            try {
                sheet.getClass().getMethod("x3").invoke(sheet);
            } catch (Exception | LinkageError ignored) {}
        } catch (RuntimeException | LinkageError failed) {
            toast(app, "Post recovery unavailable.");
        }
    }

    private static boolean current(String account) {
        return UndeleteSettings.undeleteEnabled()
                && Objects.equals(account, SyncPreferences.preferenceName());
    }

    private static void recover(Context context, String id, String nativeId, ContentValues snapshot, String account) {
        try {
            if (!current(account)) return;
            if (LazyThreadRestore.isRestoringPost(id)) {
                toast(context, "Automatic recovery is still running. Try again shortly.");
                return;
            }
            JSONObject archived = DeletedPostRestorer.cachedPost(id);
            ContentValues update = changes(id, snapshot, archived);
            if (update.size() == 0) {
                // An explicit tap may retry a miss, joining any active request.
                archived = DeletedPostRestorer.retryPost(id, System.getProperty("http.agent"));
                update = changes(id, snapshot, archived);
            }
            if (!current(account)) return;
            if (update.size() == 0) {
                toast(context, "No recoverable missing post fields were found in the archive.");
                return;
            }
            String[] guard = new String[EXPECTED.length + 1];
            guard[0] = LazyThreadRestore.MANUAL_POST_GUARD;
            for (int n = 0; n < EXPECTED.length; n++) {
                String column = EXPECTED[n];
                // c1() stores spoiler as Boolean; SQLite stores it as an integer.
                if ("spoiler".equals(column)) {
                    Boolean spoiler = snapshot.getAsBoolean(column);
                    guard[n + 1] = spoiler == null ? null : spoiler ? "1" : "0";
                } else {
                    guard[n + 1] = snapshot.getAsString(column);
                }
            }
            if (!current(account)) return;
            int changed = context.getContentResolver().update(RedditProvider.q, update, nativeId, guard);
            if (changed > 0) {
                if (update.containsKey("author") && !update.containsKey("title") && !update.containsKey("selftext_raw"))
                    RemovalIndicator.markAuthorRestored(id);
                context.getContentResolver().notifyChange(RedditProvider.B, null);
                toast(context, "Missing post content restored.");
            } else {
                toast(context, "The post changed while restoring. Reopen it and try again.");
            }
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (Exception | LinkageError failed) {
            toast(context, "Post recovery failed. Try again later.");
        } finally {
            synchronized (pending) { pending.remove(id); }
        }
    }

    private static boolean missing(String text) {
        return text == null || text.trim().isEmpty() || RemovalIndicator.isPlaceholder(text);
    }

    private static boolean bodyMissing(ContentValues row) {
        return bodyMissing(row.getAsString("selftext_raw"), row.getAsString("title"));
    }

    private static boolean bodyMissing(String body, String title) {
        // A link post may legitimately have no body. An empty body alone is not evidence of removal.
        return RemovalIndicator.isPlaceholder(body)
                || ((body == null || body.trim().isEmpty()) && RemovalIndicator.isPlaceholder(title));
    }

    private static ContentValues changes(String id, ContentValues before, JSONObject archived) {
        ContentValues update = new ContentValues();
        if (archived == null || !id.equals(archived.opt("id"))) return update;
        String author = DeletedPostRestorer.archiveText(archived, "author");
        String title = DeletedPostRestorer.archiveText(archived, "title");
        if (missing(before.getAsString("author")) && !author.isEmpty()) {
            update.put("author", author);
            String fullname = DeletedPostRestorer.archiveText(archived, "author_fullname");
            if (missing(before.getAsString("post_author_fullname")) && fullname.matches("t2_[a-z0-9]{1,13}"))
                update.put("post_author_fullname", fullname);
        }
        if (missing(before.getAsString("title")) && !title.isEmpty()) {
            String cleaned = c9.f.a(title);
            if (!missing(cleaned)) update.put("title", cleaned);
        }
        Object body = archived.opt("selftext");
        if (bodyMissing(before) && body instanceof String && !RemovalIndicator.isPlaceholder((String) body)) {
            String raw = wc.p.a((String) body);
            if (raw != null && !RemovalIndicator.isPlaceholder(raw)
                    && (!raw.trim().isEmpty() || !author.isEmpty() || !title.isEmpty())) {
                if (raw.trim().isEmpty()) raw = "";
                if (!Objects.equals(before.getAsString("selftext_raw"), raw)) {
                    // Share Sync's markdown and feed-preview renderer with translation.
                    Object flair = archived.opt("link_flair_text");
                    boolean spoiler = Boolean.TRUE.equals(before.getAsBoolean("spoiler"))
                            || Boolean.TRUE.equals(archived.opt("spoiler"))
                            || (flair instanceof String && ((String) flair).toLowerCase(Locale.ROOT).contains("spoiler"));
                    Stored.into(update, false, null, raw, spoiler);
                }
            }
        }
        return update;
    }

    /** Invoked only by the existing restore_removed provider hook, never by a second writer hook. */
    static int guardedUpdate(SQLiteOpenHelper helper, ContentValues values, String id, String[] args) {
        if (args.length != EXPECTED.length + 1 || bareId(id) == null || values == null || values.size() == 0)
            return 0;
        try {
            int kind = Integer.parseInt(args[1]);
            if (!postKind(kind)) return 0;
        } catch (NumberFormatException invalid) {
            return 0;
        }
        for (String column : values.keySet()) {
            switch (column) {
                case "author":
                case "title":
                case "selftext_raw":
                case "selftext_processed":
                case "selftext_processed_preview":
                case "post_author_fullname":
                    break;
                default:
                    return 0;
            }
        }
        // Also enforce missing-only writes at the provider boundary, independent of the caller.
        if (values.containsKey("author") && (!missing(args[2]) || missing(values.getAsString("author")))) return 0;
        if (values.containsKey("title") && (!missing(args[3]) || missing(values.getAsString("title")))) return 0;
        if (values.containsKey("post_author_fullname")
                && (!values.containsKey("author") || !missing(args[8]))) return 0;
        boolean writingBody = values.containsKey("selftext_raw");
        if (writingBody != values.containsKey("selftext_processed")
                || writingBody != values.containsKey("selftext_processed_preview")) return 0;
        if (writingBody && (!bodyMissing(args[4], args[3])
                || values.getAsString("selftext_raw") == null
                || RemovalIndicator.isPlaceholder(values.getAsString("selftext_raw")))) return 0;
        ArrayList<String> params = new ArrayList<>(EXPECTED.length + 1);
        params.add(id);
        StringBuilder where = new StringBuilder("_id=?");
        for (int n = 0; n < EXPECTED.length; n++)
            where.append(LazyThreadRestore.expected(EXPECTED[n], args[n + 1], params));
        return helper.getWritableDatabase().update("tbl_posts", values, where.toString(), params.toArray(new String[0]));
    }

    private static void toast(Context context, String text) {
        if (context != null) main.post(() -> Toast.makeText(context, text, Toast.LENGTH_LONG).show());
    }
}
