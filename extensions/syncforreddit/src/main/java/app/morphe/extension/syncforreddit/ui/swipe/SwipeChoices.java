package app.morphe.extension.syncforreddit.ui.swipe;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Context;
import android.content.ContextWrapper;
import android.content.SharedPreferences;
import android.widget.ArrayAdapter;
import android.widget.LinearLayout;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.preference.ListPreference;
import androidx.preference.Preference;
import app.morphe.extension.syncforreddit.settings.SyncUpSettings;
import app.morphe.extension.syncforreddit.ui.feedback.record.OnScreen;

/** Edit the three real native list preferences together, without changing swipe behavior. */
public final class SwipeChoices {
    private SwipeChoices() {}
    public static boolean isPatchIncluded() { return false; }

    public static void settle(pa.d screen) {
        if (!isPatchIncluded()) return;
        wire(screen, "sync_up_post_swipe_rows", "post_navigation", "Post swipe actions",
                new String[]{"0", "1", "5"});
        wire(screen, "sync_up_comment_swipe_rows", "comment_navigation", "Comment swipe actions",
                new String[]{"1", "3", "0"});
    }

    private static void wire(pa.d screen, String key, String prefix, String title, String[] defaults) {
        Preference row = screen.y(key);
        if (row == null) return;
        ListPreference[] nativeRows = new ListPreference[3];
        String[] suffix = {"first", "second", "third"};
        try {
            for (int i = 0; i < 3; i++) {
                Preference original = screen.y(prefix + "_" + suffix[i]);
                if (!(original instanceof ListPreference)) { row.H0(false); return; }
                nativeRows[i] = (ListPreference) original;
                CharSequence[] labels = nativeRows[i].V0(), values = nativeRows[i].X0();
                if (labels == null || values == null || labels.length == 0 || labels.length != values.length
                        || index(values, defaults[i]) < 0 || index(values, nativeRows[i].Y0()) < 0) {
                    row.H0(false); return;
                }
            }
            row.D0(summary(nativeRows));
            row.A0(tapped -> {
                Activity activity = activityOf(tapped.k());
                if (activity != null) {
                    try { edit(activity, title, defaults, nativeRows, tapped); }
                    catch (RuntimeException | LinkageError ignored) {
                        Toast.makeText(activity, "Could not open swipe actions", Toast.LENGTH_SHORT).show();
                    }
                }
                return true;
            });
            // Only hide the originals if we found and wired every actual list.
            for (ListPreference original : nativeRows) original.H0(false);
        } catch (RuntimeException | LinkageError ignored) {
            row.H0(false);
            for (ListPreference original : nativeRows) if (original != null) original.H0(true);
        }
    }

    private static int index(CharSequence[] values, String value) {
        if (value == null) return -1;
        for (int i = 0; i < values.length; i++) if (value.contentEquals(values[i])) return i;
        return -1;
    }

    private static String summary(ListPreference[] rows) {
        return rows[0].W0() + ", then " + rows[1].W0() + ", then " + rows[2].W0();
    }

    private static void edit(Activity activity, String title, String[] defaults,
                             ListPreference[] originals, Preference row) {
        SharedPreferences owner = SyncUpSettings.store();
        if (owner == null || activity.isFinishing()) return;
        LinearLayout body = new LinearLayout(activity);
        body.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(20 * activity.getResources().getDisplayMetrics().density);
        body.setPadding(pad, pad / 2, pad, pad / 2);
        Spinner[] spinners = new Spinner[3];
        String[] titles = {"First action", "Second action", "Third action"};
        for (int i = 0; i < 3; i++) {
            TextView label = new TextView(activity);
            label.setText(titles[i]);
            if (i != 0) label.setPadding(0, pad / 2, 0, 0);
            body.addView(label);
            Spinner spinner = new Spinner(activity);
            ArrayAdapter<CharSequence> adapter = new ArrayAdapter<>(activity,
                    android.R.layout.simple_spinner_item, originals[i].V0());
            adapter.setDropDownViewResource(android.R.layout.simple_spinner_dropdown_item);
            spinner.setAdapter(adapter);
            spinner.setSelection(index(originals[i].X0(), originals[i].Y0()));
            spinner.setContentDescription(titles[i]);
            body.addView(spinner, new LinearLayout.LayoutParams(-1, -2));
            spinners[i] = spinner;
        }
        AlertDialog dialog = OnScreen.show(new AlertDialog.Builder(activity)
                .setTitle(title).setView(body).setNegativeButton("Cancel", null)
                .setNeutralButton("Reset", null).setPositiveButton("Done", null));
        dialog.getButton(AlertDialog.BUTTON_NEUTRAL).setOnClickListener(view -> {
            for (int i = 0; i < 3; i++) spinners[i].setSelection(index(originals[i].X0(), defaults[i]));
        });
        dialog.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(view -> {
            // The app's native preference rows are bound to an account. Never write after a switch.
            if (SyncUpSettings.store() != owner) {
                Toast.makeText(activity, "Account changed; reopen settings", Toast.LENGTH_SHORT).show();
                dialog.dismiss(); return;
            }
            String[] selected = new String[3];
            for (int i = 0; i < 3; i++) {
                int at = spinners[i].getSelectedItemPosition();
                CharSequence[] values = originals[i].X0();
                if (at < 0 || at >= values.length) return;
                selected[i] = values[at].toString();
            }
            try {
                for (int i = 0; i < 3; i++) {
                    if (!selected[i].equals(originals[i].Y0()) && !originals[i].I()) {
                        Toast.makeText(activity, "This swipe action is disabled", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
                // Use the same listener and setter as Sync's list dialog, never invent a value.
                for (int i = 0; i < 3; i++) {
                    if (!selected[i].equals(originals[i].Y0()) && !originals[i].d(selected[i])) {
                        Toast.makeText(activity, "Sync did not accept this action", Toast.LENGTH_SHORT).show();
                        return;
                    }
                }
                for (int i = 0; i < 3; i++) {
                    if (!selected[i].equals(originals[i].Y0())) originals[i].a1(selected[i]);
                }
                row.D0(summary(originals));
                dialog.dismiss();
            } catch (RuntimeException | LinkageError ignored) {
                Toast.makeText(activity, "Could not save swipe actions", Toast.LENGTH_SHORT).show();
                row.D0(summary(originals));
            }
        });
    }

    private static Activity activityOf(Context context) {
        while (context instanceof ContextWrapper) {
            if (context instanceof Activity) return (Activity) context;
            Context next = ((ContextWrapper) context).getBaseContext();
            if (next == context) break;
            context = next;
        }
        return null;
    }
}
