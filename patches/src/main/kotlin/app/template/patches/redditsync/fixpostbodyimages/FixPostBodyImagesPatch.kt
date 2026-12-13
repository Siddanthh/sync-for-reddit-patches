package app.template.patches.redditsync.fixpostbodyimages

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.template.patches.redditsync.fixpostbodyimages.fingerprints.postCommentHolderBindFingerprint
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/**
 * Target app: Sync for Reddit (com.laurencedawson.reddit_sync), v23.06.30-13:39.
 *
 * Per explicit report: images embedded directly in a post's own body (selftext) — as
 * opposed to a comment — render as completely blank boxes, not a fallback link, not a
 * distorted image, just empty space.
 *
 * Confirmed by hand via apktool: post bodies and comment bodies both render through the
 * exact same HTML→Spanned pipeline, SyncHtmlToSpannedConverter (Lnc/d;->e(...), already
 * patched by fixCommentImageSizingPatch (formerly two separate patches, since merged)), driven by an Lnc/a;
 * ("Options.java") object that carries an available-width field (Lnc/a;->e:I, set via the
 * builder method Lnc/a;->d(I)Lnc/a;) that Lnc/d;->e(...) gates all image rendering on
 * (`if-lez` on that field rejects any image when it's `<= 0`).
 *
 * CommentsHtmlTextView.J(Lxa/d;Ljava/lang/String;)V — the working reference implementation
 * that renders a comment's body — always computes a real available width (screen width via
 * Lt7/y0;->b()I, minus the parent container's and the TextView's own left/right padding)
 * and calls Lnc/a;->d(I) with it before rendering.
 *
 * PostCommentHolder.h(Lxa/d;I)V — the RecyclerView view holder that renders a post's own
 * body the same way — builds its own Lnc/a; and calls Lnc/a;->e(Lxa/d;)Lnc/a; (the post
 * reference) but never calls Lnc/a;->d(I)Lnc/a; at all. That field then keeps Java/Dalvik's
 * default int value of 0, permanently failing the `if-lez` gate for every post body,
 * regardless of what the image itself is — confirmed NOT a regression from any patch in
 * this project; this branch has been unreachable for post bodies both before and after
 * every other change here.
 *
 * Resolve the actual view and options at the render call. Temporary registers
 * keep the original locals and parameters intact.
 */
val fixPostBodyImagesPatch = bytecodePatch(
    name = "Fix blank images in post bodies",
    description = "Fixes images embedded directly in a post's own body (not a comment) " +
        "showing as blank boxes in Sync for Reddit, by giving that render path the " +
        "available-width value it was never being given.",
    default = false,
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible)

    execute {
        val method = postCommentHolderBindFingerprint.method
        val code = method.implementation!!.instructions.toList()
        val sites = code.withIndex().filter { (_, instruction) ->
            val ref = (instruction as? ReferenceInstruction)?.reference as? MethodReference
            instruction.opcode == Opcode.INVOKE_VIRTUAL &&
                ref?.definingClass?.endsWith("/HtmlTextView;") == true &&
                ref.name == "H" && ref.returnType == "V" &&
                ref.parameterTypes.map { it.toString() } == listOf("Lnc/a;", "Ljava/lang/String;")
        }
        check(sites.size == 1) { "Expected one HtmlTextView body render, found ${sites.size}" }
        val (index, instruction) = sites.single()
        val call = instruction as FiveRegisterInstruction
        method.addInstructions(index, """
            move-object/from16 t0, v${call.registerC}
            move-object/from16 t1, v${call.registerD}
            invoke-static {}, Lt7/y0;->b()I
            move-result t2
            invoke-virtual {t0}, Landroid/view/View;->getParent()Landroid/view/ViewParent;
            move-result-object t3
            instance-of t4, t3, Landroid/view/View;
            if-eqz t4, :own_padding
            check-cast t3, Landroid/view/View;
            invoke-virtual {t3}, Landroid/view/View;->getPaddingLeft()I
            move-result t4
            sub-int/2addr t2, t4
            invoke-virtual {t3}, Landroid/view/View;->getPaddingRight()I
            move-result t4
            sub-int/2addr t2, t4
            :own_padding
            invoke-virtual {t0}, Landroid/view/View;->getPaddingLeft()I
            move-result t4
            sub-int/2addr t2, t4
            invoke-virtual {t0}, Landroid/view/View;->getPaddingRight()I
            move-result t4
            sub-int/2addr t2, t4
            const/4 t4, 0x1
            invoke-static {t2, t4}, Ljava/lang/Math;->max(II)I
            move-result t2
            invoke-virtual {t1, t2}, Lnc/a;->d(I)Lnc/a;
        """.trimIndent())
    }
}
