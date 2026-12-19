package app.syncit.extension;

import android.widget.LinearLayout;
import android.view.View;
import android.view.ViewParent;
import java.util.WeakHashMap;
import java.util.Map;

/**
 * Gives the width of the hidden expand chevron back to the post text.
 *
 * <p>Sync reserves room for the chevron in the text wrapper's right padding before the holder
 * draws a post. With the chevron gone, that room is unused and the text stops short of the edge.
 *
 * @noinspection unused
 */
public final class HideExpandButtonPatch {
    /** Width the expand button takes in the card layouts. */
    private static final float CHEVRON_WIDTH_DP = 38f;

    private static final Map<View, Integer> hidden = new WeakHashMap<>();

    private HideExpandButtonPatch() {}

    /**
     * Called after a post holder has set its text padding.
     *
     * @param textWrapper The wrapper holding the title, description and flair.
     */
    public static void reduceTextPadding(LinearLayout textWrapper) {
        if (textWrapper == null) return;
        boolean enabled = RuntimeSettings.enabled("morphe_appearance_hide_expand");
        if (!enabled && hidden.isEmpty()) return;
        int id = textWrapper.getResources().getIdentifier("holder_list_expand", "id",
                textWrapper.getContext().getPackageName());
        if (id == 0) return;
        View button = null;
        View candidate = textWrapper;
        // Limit the lookup to ancestors of this compact holder, not the whole feed.
        for (int depth = 0; candidate != null && depth < 3; depth++) {
            if (candidate.getClass().getName().contains("RecyclerView")) break;
            button = candidate.findViewById(id);
            if (button != null) break;
            ViewParent parent = candidate.getParent();
            candidate = parent instanceof View ? (View) parent : null;
        }
        if (button == null) return;
        if (!enabled) {
            Integer original = hidden.remove(button);
            if (original != null && button.getVisibility() == View.GONE) button.setVisibility(original);
            return;
        }
        if (!hidden.containsKey(button) || button.getVisibility() != View.GONE) {
            hidden.put(button, button.getVisibility());
        }
        button.setVisibility(View.GONE);

        int reduce = Math.round(
                CHEVRON_WIDTH_DP * textWrapper.getResources().getDisplayMetrics().density);
        int right = textWrapper.getPaddingRight();
        int reduced = Math.max(0, right - reduce);
        if (reduced != right) {
            textWrapper.setPadding(
                    textWrapper.getPaddingLeft(),
                    textWrapper.getPaddingTop(),
                    reduced,
                    textWrapper.getPaddingBottom()
            );
        }
    }
}
