package app.morphe.extension.syncforreddit.ui.mature;

import android.app.AlertDialog;
import android.content.Context;
import android.widget.CheckBox;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.view.View;
import androidx.preference.Preference;
import java.lang.ref.WeakReference;
import app.morphe.extension.shared.Logger;
import app.morphe.extension.syncforreddit.ui.feedback.record.OnScreen;

/** User-initiated account changes only; the listing notice never writes or opens a dialog. */
public final class MatureContentDialog {
    private MatureContentDialog() {}
    public static boolean isPatchIncluded() { return false; }

    public static void settle(pa.d screen) {
        if (screen == null || !isPatchIncluded()) return;
        try {
            Preference row = screen.y("sync_up_mature_content");
            if (row != null) row.A0(tapped -> {
                try { show(tapped.k(), null); }
                catch (Throwable ex) { Logger.printInfo(() -> "mature content: could not open dialog"); }
                return true;
            });
        } catch (Throwable ex) {
            Logger.printInfo(() -> "mature content: could not wire the settings row");
        }
    }

    public static void show(Context context, String ignoredSubreddit) {
        if (!isPatchIncluded() || OnScreen.hiding()) return;
        String account = MatureContent.account();
        if (account == null) {
            OnScreen.show(new AlertDialog.Builder(context).setTitle("Show mature content")
                    .setMessage("Sign in and open your feed first.").setPositiveButton("Done", null));
            return;
        }
        LinearLayout column = new LinearLayout(context);
        column.setOrientation(LinearLayout.VERTICAL);
        int pad = Math.round(24 * context.getResources().getDisplayMetrics().density);
        column.setPadding(pad, pad / 2, pad, 0);
        TextView words = new TextView(context);
        words.setText("This changes Reddit account settings for u/" + account
                + ", not just Sync. Reddit may limit mature posts in third-party apps. "
                + "Only continue if you are 18 or older. Reddit may still refuse access.");
        column.addView(words);
        CheckBox adult = new CheckBox(context);
        adult.setText("I am 18 or older and want to enable mature content");
        column.addView(adult);
        CheckBox create = new CheckBox(context);
        create.setText("If needed, allow creation of a private subreddit named after my account. "
                + "Its name and moderator relationship may be visible; it is a persistent Reddit community.");
        column.addView(create);
        TextView status = new TextView(context);
        status.setVisibility(View.GONE);
        column.addView(status);
        android.widget.ScrollView scroll = new android.widget.ScrollView(context);
        scroll.addView(column);
        AlertDialog dialog = OnScreen.show(new AlertDialog.Builder(context)
                .setTitle("Show mature content?").setView(scroll)
                .setNegativeButton("Cancel", null).setPositiveButton("Apply", null));
        if (dialog == null) return;
        android.widget.Button go = dialog.getButton(AlertDialog.BUTTON_POSITIVE);
        android.widget.Button cancel = dialog.getButton(AlertDialog.BUTTON_NEGATIVE);
        go.setEnabled(false);
        adult.setOnCheckedChangeListener((button, checked) -> go.setEnabled(checked));
        go.setOnClickListener(v -> {
            if (!adult.isChecked()) return;
            go.setEnabled(false);
            adult.setEnabled(false);
            create.setEnabled(false);
            cancel.setEnabled(false);
            dialog.setCancelable(false);
            status.setVisibility(View.VISIBLE);
            status.setText("Checking…");
            WeakReference<AlertDialog> held = new WeakReference<>(dialog);
            WeakReference<TextView> message = new WeakReference<>(status);
            MatureContent.turnOn(account, create.isChecked(), new MatureContent.Listener() {
                @Override public void step(String doing) {
                    AlertDialog current = held.get();
                    TextView text = message.get();
                    if (current != null && current.isShowing() && text != null) text.setText(doing);
                }
                @Override public void done(String said) { finish(said); }
                @Override public void failed(String why) { finish(why); }
                private void finish(String result) {
                    AlertDialog current = held.get();
                    TextView text = message.get();
                    if (current == null || !current.isShowing() || text == null) return;
                    text.setText(result);
                    current.setCancelable(true);
                    android.widget.Button button = current.getButton(AlertDialog.BUTTON_POSITIVE);
                    button.setText("Done");
                    button.setOnClickListener(tapped -> current.dismiss());
                    button.setEnabled(true);
                    current.getButton(AlertDialog.BUTTON_NEGATIVE).setVisibility(View.GONE);
                }
            });
        });
    }
}
