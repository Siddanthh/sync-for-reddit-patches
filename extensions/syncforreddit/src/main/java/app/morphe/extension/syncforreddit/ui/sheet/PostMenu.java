package app.morphe.extension.syncforreddit.ui.sheet;

import android.app.Activity;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import java.lang.ref.WeakReference;
import java.util.WeakHashMap;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;

import androidx.annotation.Nullable;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.settings.ButtonsEditor;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;

/**
 * Choosing which rows the post's menu shows, and in what order.
 *
 * <p>The menu is a layout: a column of rows, each with an id of Sync's (<code>more_save</code>,
 * <code>more_share</code>), and the rows this bundle adds after them, which are known by stable
 * tags. Once the menu has built itself, the rows are taken out and put back in the chosen
 * order, and the ones left out are hidden. A row Sync hid itself because it does not apply
 * (Save on a post that cannot be saved, the moderator rows) stays hidden whatever is chosen:
 * this orders and leaves out, and never shows a row that Sync did not.
 *
 * <p>Until something is chosen the menu is left exactly as Sync draws it, dividers and all.
 * Once a choice is made the two dividers go, since they no longer divide anything in
 * particular.
 */
public final class PostMenu {
    private PostMenu() {}

    public static final String KEY = "sync_up_post_menu";
    public static final String ROW = "sync_up_post_menu_rows";

    /** A divider, which may stand anywhere in the list and as often as wanted. */
    static final String DIVIDER = "divider";

    /** Sync's own menu: every row, with its two dividers where Sync draws them. */
    private static final List<String> SYNCS = Arrays.asList("crosspost", "awards", "upvote",
            "downvote", "save", "hide", "edit", "delete", "replies", "flair", "mark_as_read",
            "share", "watch", "report", DIVIDER, "profile", "subreddit", "explore", "external",
            "wayback", "archive_today", DIVIDER, "copy", "translate", "filter", "restore_filter", "add_multi",
            "restore_post", "report_problem");

    /** Every row, by key, with its name, in Sync's own order. */
    private static final Map<String, String> ROWS = new LinkedHashMap<>();

    static {
        ROWS.put("crosspost", "Crosspost");
        ROWS.put("awards", "Awards");
        ROWS.put("upvote", "Upvote");
        ROWS.put("downvote", "Downvote");
        ROWS.put("save", "Save");
        ROWS.put("hide", "Hide");
        ROWS.put("edit", "Edit");
        ROWS.put("delete", "Delete");
        ROWS.put("replies", "Reply notifications");
        ROWS.put("flair", "Flair");
        ROWS.put("mark_as_read", "Mark as read");
        ROWS.put("share", "Share");
        ROWS.put("watch", "Watch");
        ROWS.put("report", "Report");
        ROWS.put("profile", "The author's profile");
        ROWS.put("subreddit", "The subreddit");
        ROWS.put("explore", "Explore domain");
        ROWS.put("external", "Open in browser");
        ROWS.put("wayback", "Open in Wayback Machine");
        ROWS.put("archive_today", "Open in archive.today");
        ROWS.put("copy", "Copy...");
        ROWS.put("translate", "Translate text");
        ROWS.put("filter", "Filter...");
        ROWS.put("add_multi", "Add to multi");
        ROWS.put("restore_filter", "Restore filter");
        ROWS.put("restore_post", "Restore post");
        ROWS.put("report_problem", "Report a Sync problem");
    }

    /** Each row's icon, as the menu draws it. */
    private static final Map<String, String> ICONS = new HashMap<>();

    static {
        String[][] icons = {
            {"crosspost", "ic_axis_arrow"}, {"awards", "outline_medal"},
            {"upvote", "ic_arrow_upward_white_24dp"}, {"downvote", "ic_arrow_downward_white_24dp"},
            {"save", "outline_bookmark_border_24"}, {"hide", "ic_close_white_24dp"},
            {"edit", "outline_edit_24"}, {"delete", "outline_delete_24"},
            {"replies", "markunread_mailbox_outline"}, {"flair", "outline_label_24"},
            {"mark_as_read", "outline_check_24"}, {"share", "outline_share_24"},
            {"watch", "outline_access_time_24"}, {"report", "outline_report_24"},
            {"profile", "outline_account_circle_24"}, {"subreddit", "ic_subreddits_circle_outline"},
            {"explore", "outline_explore_24"}, {"external", "outline_open_in_browser_24"},
            {"wayback", "outline_history_24"}, {"archive_today", "outline_history_24"},
            {"copy", "ic_content_copy_black_24dp"}, {"translate", "outline_translate_24"},
            {"filter", "ic_filter_list_black_24dp"}, {"add_multi", "outline_playlist_add_24"},
            {"report_problem", "outline_report_24"},
            {"restore_filter", "ic_filter_list_black_24dp"}, {"restore_post", "outline_restore_24"},
        };
        for (String[] pair : icons) ICONS.put(pair[0], pair[1]);
    }

    // Stable tags assigned by the contributing patches, including the Mix recovery actions.
    private static final Map<String, String> BY_TAG = new HashMap<>();
    static {
        BY_TAG.put("sync_up_post_menu_wayback", "wayback");
        BY_TAG.put("sync_up_post_menu_archive_today", "archive_today");
        BY_TAG.put("sync_up_post_menu_report_problem", "report_problem");
        BY_TAG.put("mix_restore_filter", "restore_filter");
        BY_TAG.put("mix_manual_restore_post", "restore_post");
    }

    public static boolean isPatchIncluded() {
        return false;
    }

    /** A pending root belongs to one particular sheet, never whichever sheet opens next. */
    private static final Map<Object, WeakReference<View>> WAITING = new WeakHashMap<>();

    public static void arrange(Object sheet, View root) {
        if (!isPatchIncluded() || sheet == null) return;
        WAITING.remove(sheet);
        if (root != null && chosen() != null) WAITING.put(sheet, new WeakReference<>(root));
    }

    public static void showing(Object sheet) {
        if (!isPatchIncluded()) return;
        WeakReference<View> pending = WAITING.remove(sheet);
        View root = pending == null ? null : pending.get();
        List<String> chosen = chosen();
        if (root == null || chosen == null) return;
        try {
            put(root, chosen);
        } catch (RuntimeException ignored) {
            Logger.printInfo(() -> "post menu: could not arrange the rows");
        }
    }

    /** @return The keys chosen, in order, or null where nothing has been chosen. */
    @Nullable
    static List<String> chosen() {
        String saved = SyncUpSettings.word(KEY, "");
        if (saved.isEmpty()) return null;
        List<String> keys = new ArrayList<>();
        int dividers = 0;
        for (String key : saved.split(",")) {
            if (DIVIDER.equals(key)) {
                if (dividers++ < 32) keys.add(key);
            } else if (ROWS.containsKey(key) && !keys.contains(key)) {
                keys.add(key);
            }
        }
        // Backups from upstream predate our two Mix actions; preserve them on migration.
        if (!SyncUpSettings.flag(KEY + "_unified", false)) {
            if (!keys.contains("restore_filter")) keys.add("restore_filter");
            if (!keys.contains("restore_post")) keys.add("restore_post");
        }
        for (String key : keys) if (!DIVIDER.equals(key)) return keys;
        return null;
    }

    private static void put(View root, List<String> chosen) {
        int anchorId = idOf(root.getContext(), "more_hide");
        if (anchorId == 0) return;
        View anchor = root.findViewById(anchorId);
        if (anchor == null || !(anchor.getParent() instanceof LinearLayout)) return;
        LinearLayout column = (LinearLayout) anchor.getParent();
        Map<String, View> rows = new LinkedHashMap<>();
        List<View> dividers = new ArrayList<>();
        List<View> original = new ArrayList<>();
        Map<View, Integer> visibility = new HashMap<>();
        int first = -1;
        boolean unknownVisible = false;
        for (int at = 0; at < column.getChildCount(); at++) {
            View child = column.getChildAt(at);
            original.add(child);
            visibility.put(child, child.getVisibility());
            String key = keyOf(child);
            if (key != null) {
                // An unfamiliar duplicate layout is not safe to rearrange.
                if (rows.put(key, child) != null) return;
                if (first < 0) first = at;
            } else if (child.getClass().getName().endsWith(".CustomSubtleDividerView")) {
                dividers.add(child);
            } else if (first >= 0 && child.getVisibility() == View.VISIBLE && child.isClickable()) {
                unknownVisible = true;
            }
        }
        if (first < 0 || rows.size() < 4) return;
        View model = dividers.isEmpty() ? null : dividers.get(0);
        List<View> ordered = new ArrayList<>();
        boolean lastWasDivider = true;
        boolean visible = false;
        for (String key : chosen) {
            if (DIVIDER.equals(key)) {
                if (!lastWasDivider) {
                    ordered.add(dividerLike(column.getContext(), model));
                    lastWasDivider = true;
                }
                continue;
            }
            View row = rows.remove(key);
            if (row == null) continue;
            ordered.add(row);
            if (row.getVisibility() == View.VISIBLE) {
                lastWasDivider = false;
                visible = true;
            }
        }
        // A choice containing only inapplicable rows must not strand the reader.
        if (!visible && !unknownVisible) return;
        tidy(ordered);
        try {
            // Remove only recognized rows and the native dividers, keeping all other views.
            for (View divider : dividers) column.removeView(divider);
            for (View row : ordered) if (row.getParent() == column) column.removeView(row);
            for (View row : rows.values()) {
                column.removeView(row);
                row.setVisibility(View.GONE);
            }
            int at = first;
            for (View row : ordered) column.addView(row, Math.min(at++, column.getChildCount()));
            // Keep hidden native rows bound and findable; never remove the actual listeners.
            for (View row : rows.values()) column.addView(row);
        } catch (RuntimeException error) {
            // Restore the original native layout if a device refuses a re-parenting operation.
            column.removeAllViews();
            for (View row : original) {
                row.setVisibility(visibility.get(row));
                column.addView(row);
            }
        }
    }

    /** A divider drawn as Sync's own are: the same height, margins and color. */
    private static View dividerLike(Context context, @Nullable View model) {
        View divider = new View(context);
        divider.setTag(DIVIDER);
        float density = context.getResources().getDisplayMetrics().density;
        ViewGroup.LayoutParams at = model == null ? null : model.getLayoutParams();
        LinearLayout.LayoutParams place = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.MATCH_PARENT,
                at != null && at.height > 0 ? at.height : Math.max(1, Math.round(density)));
        if (at instanceof ViewGroup.MarginLayoutParams) {
            ViewGroup.MarginLayoutParams margins = (ViewGroup.MarginLayoutParams) at;
            place.setMargins(margins.leftMargin, margins.topMargin, margins.rightMargin,
                    margins.bottomMargin);
        } else {
            place.topMargin = place.bottomMargin = Math.round(8 * density);
        }
        divider.setLayoutParams(place);
        android.graphics.drawable.Drawable look = model == null ? null : model.getBackground();
        if (look != null && look.getConstantState() != null) {
            divider.setBackground(look.getConstantState().newDrawable().mutate());
        } else {
            divider.setBackgroundColor(0x1F888888);
        }
        return divider;
    }

    /** Takes out a divider with nothing shown after it before the next one or the end. */
    private static void tidy(List<View> ordered) {
        boolean seenRowSince = false;
        for (int at = ordered.size() - 1; at >= 0; at--) {
            View view = ordered.get(at);
            if (DIVIDER.equals(view.getTag())) {
                if (!seenRowSince) ordered.remove(at);
                seenRowSince = false;
            } else if (view.getVisibility() == View.VISIBLE) {
                seenRowSince = true;
            }
        }
    }

    @Nullable
    private static String keyOf(View child) {
        if (child.getId() != View.NO_ID) {
            try {
                String name = child.getResources().getResourceEntryName(child.getId());
                if (name.startsWith("more_")) {
                    String key = name.substring("more_".length());
                    if (ROWS.containsKey(key)) return key;
                }
            } catch (Throwable ignored) {
                // Not one of Sync's.
            }
        }
        Object tag = child.getTag();
        return tag instanceof String ? BY_TAG.get((String) tag) : null;
    }

    private static int idOf(Context context, String name) {
        return context.getResources().getIdentifier(name, "id", context.getPackageName());
    }

    /** Wires the row that opens the editor, where a settings screen holds it. */
    public static void settle(pa.d screen) {
        if (!isPatchIncluded()) return;
        try {
            androidx.preference.Preference row = screen.y(ROW);
            if (row == null) return;
            row.D0(summary());
            row.A0(tapped -> {
                Activity activity = activityOf(tapped.k());
                if (activity != null) edit(activity, tapped);
                return true;
            });
        } catch (Throwable ex) {
            Logger.printInfo(() -> "post menu: could not settle its row: " + ex);
        }
    }

    private static String summary() {
        List<String> chosen = chosen();
        if (chosen == null) return "As Sync draws it";

        StringBuilder said = new StringBuilder();
        for (String key : chosen) {
            if (DIVIDER.equals(key)) continue;
            if (said.length() > 0) said.append(", ");
            said.append(ROWS.get(key));
        }
        return said.toString();
    }

    private static void edit(Activity activity, androidx.preference.Preference row) {
        List<ButtonsEditor.Choice> all = new ArrayList<>();
        for (Map.Entry<String, String> entry : ROWS.entrySet()) {
            all.add(new ButtonsEditor.Choice(entry.getKey(), entry.getValue(),
                    iconOf(activity, entry.getKey())));
        }
        all.add(new ButtonsEditor.Choice(DIVIDER, "Divider", null).free());
        SharedPreferences owner = SyncUpSettings.store();
        if (owner == null) return;
        List<String> defaults = new ArrayList<>(SYNCS);
        List<String> chosen = chosen();
        List<String> shown = chosen == null ? defaults : chosen;
        ButtonsEditor.show(activity, new ButtonsEditor.Spec()
                        .title("Post menu")
                        .note("Drag a row or a divider by its handle, and turn a row on or off with "
                                + "its switch. A row that does not apply to a post, such as Edit "
                                + "on someone else's, is still left out.")
                        .ends("Top", "Bottom")
                        .least(1).repeatable(DIVIDER, "Add a divider"),
                all, shown, defaults, picked -> {
                    // Sync's own order with everything on is the same as nothing chosen, and
                    // is kept as nothing chosen, so the dividers stay.
                    String value = picked.equals(defaults) ? "" : String.join(",", picked);
                    if (SyncUpSettings.store() != owner) return;
                    owner.edit().putString(KEY, value).putBoolean(KEY + "_unified", true).apply();
                    row.D0(summary());
                });
    }

    @Nullable
    private static android.graphics.drawable.Drawable iconOf(Context context, String key) {
        try {
            int id = context.getResources().getIdentifier(ICONS.get(key), "drawable",
                    context.getPackageName());
            return id == 0 ? null : context.getDrawable(id).mutate();
        } catch (Throwable ex) {
            return null;
        }
    }

    @Nullable
    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            context = ((ContextWrapper) context).getBaseContext();
        }
        return null;
    }

}
