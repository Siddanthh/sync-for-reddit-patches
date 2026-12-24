package app.syncit.extension;

import android.text.SpannableString;
import android.text.Spanned;
import android.util.TypedValue;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.widget.LinearLayout;
import android.widget.TextView;

/**
 * Moves the score line out of a post's description and into the bottom row of the smaller card,
 * with the post's flair right-aligned after the points and comments.
 *
 * <p>Sync builds the author line and the score line as one piece of text, so the layout cannot
 * place the score under the author by itself. The score keeps the spans it was drawn with, which
 * includes the score colour.
 *
 * @noinspection unused
 */
public final class CardScoreReorder {
    private static final String BOTTOM_TAG = "syncit_card_bottom";
    private static final String SCORE_TAG = "syncit_card_score";

    private CardScoreReorder() {}

    /**
     * Called after a post description has been drawn.
     *
     * @param description The description view, holding the author line and possibly a score line.
     */
    public static void split(TextView description) {
        if (description == null || !(description.getParent() instanceof LinearLayout)) {
            return;
        }

        LinearLayout wrapper = (LinearLayout) description.getParent();
        LinearLayout bottom = findBottom(wrapper);
        if (bottom == null) {
            // Not the layout this patch rearranges.
            return;
        }

        // Cancel any pending measurement from a previous holder bind, even when this
        // post has no score or the setting has been switched off.
        if (bottom.getTag() instanceof LayoutState) {
            ((LayoutState) bottom.getTag()).cancelHeight();
        }
        if (!RuntimeSettings.enabled("morphe_appearance_reorder_score")) {
            restore(bottom, description, wrapper);
            return;
        }

        TextView scoreView = findScoreView(bottom);
        if (scoreView == null || !prepare(bottom, description, wrapper)) return;

        CharSequence text = description.getText();
        if (!(text instanceof Spanned)) {
            hide(scoreView, bottom, description, wrapper);
            return;
        }

        Spanned full = (Spanned) text;
        String plain = full.toString();
        int newline = plain.lastIndexOf('\n');
        if (newline < 0 || newline + 1 >= plain.length()) {
            // No score line on this post, or it was turned off.
            hide(scoreView, bottom, description, wrapper);
            return;
        }

        int start = newline + 1;
        int end = plain.length();

        SpannableString score = new SpannableString(full.subSequence(start, end));
        for (Object span : full.getSpans(start, end, Object.class)) {
            int spanStart = Math.max(0, full.getSpanStart(span) - start);
            int spanEnd = Math.min(score.length(), full.getSpanEnd(span) - start);
            if (spanEnd <= spanStart) {
                continue;
            }
            try {
                score.setSpan(span, spanStart, spanEnd, full.getSpanFlags(span));
            } catch (Throwable ignored) {
                // A span this container cannot hold is dropped; the rest still draws.
            }
        }

        // Keep the author line, and everything standing over it, in the description.
        description.setText(full.subSequence(0, newline));

        scoreView.setTextSize(TypedValue.COMPLEX_UNIT_PX, description.getTextSize());
        scoreView.setTypeface(description.getTypeface());
        scoreView.setTextColor(description.getCurrentTextColor());
        scoreView.setPadding(
                description.getPaddingLeft(), 0, description.getPaddingRight(), 0);
        scoreView.setText(score);
        scoreView.setVisibility(View.VISIBLE);

        // The score takes the leftover width, which pushes the flair to the right edge.
        if (scoreView.getLayoutParams() instanceof LinearLayout.LayoutParams) {
            LinearLayout.LayoutParams params =
                    (LinearLayout.LayoutParams) scoreView.getLayoutParams();
            params.width = 0;
            params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
            params.weight = 1f;
            scoreView.setLayoutParams(params);
        }
        scoreView.setGravity(Gravity.CENTER_VERTICAL | Gravity.START);
        bottom.setGravity(Gravity.CENTER_VERTICAL);

        fillHeight(description, wrapper, bottom);
    }

    /**
     * Stretches the text block over the whole row, so the title sits at the top, the score and
     * flair at the bottom, and the author line is centered between them.
     */
    private static void fillHeight(TextView description, LinearLayout wrapper, LinearLayout bottom) {
        View row = (View) wrapper.getParent();
        if (row == null) {
            return;
        }

        agree(description, true);
        wrapper.setGravity(Gravity.TOP);

        // Measure the row from the content first, then pin the text block to that height.
        ViewGroup.LayoutParams wrapperParams = wrapper.getLayoutParams();
        wrapperParams.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        wrapper.setLayoutParams(wrapperParams);

        if (!(bottom.getTag() instanceof LayoutState)) return;
        LayoutState state = (LayoutState) bottom.getTag();
        state.cancelHeight();
        // row.post() can run before the new holder has been measured and pin the old
        // post's height. Only use a fresh layout, and cancel on recycle/detach.
        state.measure = new FreshHeight(row, wrapper, bottom, state);
        state.measure.start();
    }

    /** Gives a middle line a share of the leftover height, or none. */
    private static void agree(View view, boolean weighted) {
        if (!(view.getLayoutParams() instanceof LinearLayout.LayoutParams)) {
            return;
        }
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) view.getLayoutParams();
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        params.weight = weighted ? 1f : 0f;
        view.setLayoutParams(params);
        if (view instanceof TextView) {
            ((TextView) view).setGravity(weighted ? Gravity.CENTER_VERTICAL : Gravity.TOP);
        }
    }

    /** Snapshot only the native properties this feature changes; the disabled XML stays stock. */
    private static final class LayoutState {
        final View flair;
        final int flairIndex;
        final ViewGroup.LayoutParams flairParams;
        final LinearLayout.LayoutParams descriptionParams;
        final int descriptionGravity;
        final int wrapperGravity;
        final int wrapperHeight;
        FreshHeight measure;

        void cancelHeight() {
            if (measure != null) {
                measure.cancel();
                measure = null;
            }
        }

        LayoutState(View flair, LinearLayout wrapper, TextView description) {
            this.flair = flair;
            this.flairIndex = wrapper.indexOfChild(flair);
            this.flairParams = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) flair.getLayoutParams());
            this.descriptionParams = new LinearLayout.LayoutParams((LinearLayout.LayoutParams) description.getLayoutParams());
            this.descriptionGravity = description.getGravity();
            this.wrapperGravity = wrapper.getGravity();
            this.wrapperHeight = wrapper.getLayoutParams().height;
        }
    }

    private static final class FreshHeight implements
            android.view.ViewTreeObserver.OnPreDrawListener, View.OnAttachStateChangeListener {
        final View row;
        final LinearLayout wrapper, bottom;
        final LayoutState state;
        android.view.ViewTreeObserver observer;

        FreshHeight(View row, LinearLayout wrapper, LinearLayout bottom, LayoutState state) {
            this.row = row;
            this.wrapper = wrapper;
            this.bottom = bottom;
            this.state = state;
        }

        void start() {
            observer = row.getViewTreeObserver();
            if (!observer.isAlive()) { cancel(); return; }
            observer.addOnPreDrawListener(this);
            row.addOnAttachStateChangeListener(this);
        }

        void cancel() {
            if (observer != null && observer.isAlive()) observer.removeOnPreDrawListener(this);
            else if (row.getViewTreeObserver().isAlive()) row.getViewTreeObserver().removeOnPreDrawListener(this);
            row.removeOnAttachStateChangeListener(this);
            if (state.measure == this) state.measure = null;
        }

        @Override public boolean onPreDraw() {
            if (state.measure != this || bottom.getTag() != state
                    || !RuntimeSettings.enabled("morphe_appearance_reorder_score")) {
                cancel();
                return true;
            }
            if (row.isLayoutRequested() || wrapper.isLayoutRequested()) return true;
            int height = row.getHeight();
            cancel();
            ViewGroup.LayoutParams params = wrapper.getLayoutParams();
            if (height > 0 && params != null && params.height != height) {
                params.height = height;
                wrapper.setLayoutParams(params);
            }
            return true;
        }

        @Override public void onViewAttachedToWindow(View view) {}
        @Override public void onViewDetachedFromWindow(View view) { cancel(); }
    }

    private static int dp(View view, float value) {
        return Math.round(value * view.getResources().getDisplayMetrics().density);
    }

    private static boolean prepare(LinearLayout bottom, TextView description, LinearLayout wrapper) {
        if (bottom.getTag() instanceof LayoutState) return true;
        int id = wrapper.getResources().getIdentifier("holder_list_generic_extra_wrapper", "id",
                wrapper.getContext().getPackageName());
        View flair = id == 0 ? null : wrapper.findViewById(id);
        // Unknown layouts retain their exact original structure.
        if (flair == null || flair.getParent() != wrapper ||
                !(flair.getLayoutParams() instanceof LinearLayout.LayoutParams) ||
                !(description.getLayoutParams() instanceof LinearLayout.LayoutParams) ||
                wrapper.getLayoutParams() == null) return false;
        LayoutState state = new LayoutState(flair, wrapper, description);
        LinearLayout.LayoutParams inline = new LinearLayout.LayoutParams(
                ViewGroup.LayoutParams.WRAP_CONTENT, ViewGroup.LayoutParams.WRAP_CONTENT);
        inline.gravity = Gravity.CENTER_VERTICAL;
        inline.setMarginStart(dp(wrapper, 8));
        wrapper.removeView(flair);
        bottom.addView(flair, inline);
        bottom.setTag(state);
        bottom.setVisibility(View.VISIBLE);
        LinearLayout.LayoutParams params = (LinearLayout.LayoutParams) description.getLayoutParams();
        params.topMargin = dp(wrapper, 4);
        description.setLayoutParams(params);
        return true;
    }

    /** The native description was already redrawn by Sync before the hook runs. */
    private static void restore(LinearLayout bottom, TextView description, LinearLayout wrapper) {
        if (!(bottom.getTag() instanceof LayoutState)) return;
        LayoutState state = (LayoutState) bottom.getTag();
        if (state.flair.getParent() == bottom) {
            bottom.removeView(state.flair);
            wrapper.addView(state.flair, Math.min(state.flairIndex, wrapper.getChildCount()), state.flairParams);
        }
        TextView score = findScoreView(bottom);
        if (score != null) {
            score.setText("");
            score.setVisibility(View.GONE);
        }
        description.setLayoutParams(state.descriptionParams);
        description.setGravity(state.descriptionGravity);
        wrapper.setGravity(state.wrapperGravity);
        ViewGroup.LayoutParams params = wrapper.getLayoutParams();
        if (params != null) {
            params.height = state.wrapperHeight;
            wrapper.setLayoutParams(params);
        }
        bottom.setVisibility(View.GONE);
        bottom.setTag(BOTTOM_TAG);
    }

    private static LinearLayout findBottom(ViewGroup wrapper) {
        for (int i = 0; i < wrapper.getChildCount(); i++) {
            View child = wrapper.getChildAt(i);
            if (child instanceof LinearLayout
                    && (BOTTOM_TAG.equals(child.getTag()) || child.getTag() instanceof LayoutState)) {
                return (LinearLayout) child;
            }
        }
        return null;
    }

    private static TextView findScoreView(ViewGroup bottom) {
        for (int i = 0; i < bottom.getChildCount(); i++) {
            View child = bottom.getChildAt(i);
            if (child instanceof TextView && SCORE_TAG.equals(String.valueOf(child.getTag()))) {
                return (TextView) child;
            }
        }
        return null;
    }

    private static void hide(
            TextView scoreView, LinearLayout bottom, TextView description, LinearLayout wrapper) {
        scoreView.setText("");
        scoreView.setVisibility(View.GONE);
        // With no score to push against, align the flair itself to the right edge.
        bottom.setGravity(Gravity.END | Gravity.CENTER_VERTICAL);
        releaseHeight(description, wrapper);
    }

    /** Returns the row to its content height when there is no score line to anchor at the bottom. */
    private static void releaseHeight(TextView description, LinearLayout wrapper) {
        agree(description, false);
        wrapper.setGravity(Gravity.CENTER_VERTICAL);

        ViewGroup.LayoutParams params = wrapper.getLayoutParams();
        params.height = ViewGroup.LayoutParams.WRAP_CONTENT;
        wrapper.setLayoutParams(params);
    }
}
