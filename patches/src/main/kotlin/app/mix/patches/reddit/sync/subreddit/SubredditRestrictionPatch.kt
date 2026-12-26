/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 * See included NOTICE for GPLv3 §7(b) and §7(c) terms.
 */
package app.mix.patches.reddit.sync.subreddit

import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.mix.patches.reddit.sync.shared.apiClientHook
import app.mix.patches.reddit.sync.shared.installOkHttpInterceptor
import app.mix.patches.reddit.sync.shared.themePatch
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.smali.ExternalLabel

private const val POSTS = "Lcom/laurencedawson/reddit_sync/ui/fragments/posts/BasePostsFragment;"
private const val VIEW = "Lapp/mix/extension/syncforreddit/subreddit/SubredditRestrictionView;"
private const val REFRESH = "$POSTS->mSwipeRefreshLayout:Landroidx/swiperefreshlayout/widget/SwipeRefreshLayout;"
private const val CURSOR = "$POSTS->s0:Landroid/database/Cursor;"

@Suppress("unused")
val subredditRestrictionPatch = patch(
    name = "Show subreddit restrictions",
    description = "Explains confirmed subreddit restrictions when a feed has no posts.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch, apiClientHook, subredditPagePatch, themePatch)
    compatibleWith(COMPATIBILITY_SYNC)
    execute {
        installOkHttpInterceptor("Lapp/mix/extension/syncforreddit/subreddit/SubredditRestrictionInterceptor;")
        val loading = Fingerprint(definingClass = POSTS, parameters = listOf("Z", "Z"), returnType = "V").method
        val error = Fingerprint(definingClass = POSTS, parameters = listOf("Lcom/android/volley/VolleyError;"),
            returnType = "V").method
        loading.addInstructions(0, """
            if-eqz p2, :loaded
            iget-object t0, p0, $REFRESH
            invoke-static {t0}, $VIEW->hide(Landroid/view/View;)V
        """.trimIndent(), ExternalLabel("loaded", loading.getInstruction(0)))
        error.addInstructions(0, """
            iget-object t0, p0, $REFRESH
            iget-object t1, p0, $CURSOR
            invoke-static {t0, t1, p1}, $VIEW->show(Landroid/view/View;Landroid/database/Cursor;Lcom/android/volley/VolleyError;)Z
            move-result t0
            if-eqz t0, :native_error
            const/4 t0, 0x0
            invoke-virtual {p0, t0, t0}, $POSTS->${loading.name}(ZZ)V
            return-void
        """.trimIndent(), ExternalLabel("native_error", error.getInstruction(0)))
    }
}
