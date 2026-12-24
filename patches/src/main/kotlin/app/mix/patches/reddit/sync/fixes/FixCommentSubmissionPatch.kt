/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */

package app.mix.patches.reddit.sync.fixes

import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.interceptHttpRequests
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val COMMENT_SUBMISSION = "Lapp/mix/extension/syncforreddit/fixes/CommentSubmission;"

@Suppress("unused")
val fixCommentSubmissionPatch = patch(
    name = "Fix comment submission status",
    description = "Reads modern comment responses, displays confirmed comments promptly and avoids duplicate retries for uncertain submissions.",
    default = true,
) {
    compatibleWith(COMPATIBILITY_SYNC)
    dependsOn(sharedExtensionPatch, interceptHttpRequests, app.unified.credits.attributionPatch)

    execute {
        CommentResponseFingerprint.method.apply {
            val check = indexOfFirstInstructionOrThrow {
                getReference<MethodReference>()?.let {
                    it.definingClass == "Lorg/apache/commons/lang3/StringUtils;" && it.name == "contains" &&
                        it.parameterTypes == listOf("Ljava/lang/CharSequence;", "Ljava/lang/CharSequence;")
                } == true
            }
            val body = getInstruction<FiveRegisterInstruction>(check).registerC
            replaceInstruction(check, "invoke-static {v$body}, $COMMENT_SUBMISSION->hasNoErrors(Ljava/lang/String;)Z")
        }
        Fingerprint(
            definingClass = "Lapp/morphe/extension/syncforreddit/http/comments/PostedCommentPatch;",
            name = "isPatchIncluded",
        ).method.returnEarly(true)
        CommentErrorNotificationFingerprint.method.apply {
            val type = getInstruction(indexOfFirstInstructionOrThrow { opcode == Opcode.IGET })
                .getReference<FieldReference>()!!
            val notify = indexOfFirstInstructionOrThrow {
                getReference<MethodReference>()?.let {
                    it.definingClass == "Ljava/lang/System;" && it.name == "currentTimeMillis"
                } == true
            }
            val title = implementation!!.instructions.drop(notify).first {
                it.getReference<MethodReference>()?.parameterTypes == listOf("Ljava/lang/CharSequence;")
            } as FiveRegisterInstruction
            addInstructions(notify, """
                iget t0, p0, $type
                invoke-static {t0, p1}, $COMMENT_SUBMISSION->unconfirmed(ILjava/lang/String;)Z
                move-result t0
                if-eqz t0, :notify
                const-string v${title.registerD}, "Couldn't confirm comment submission"
                const-string p1, "Refresh the thread before trying again."
                const/4 p2, 0x0
            """.trimIndent(), ExternalLabel("notify", getInstruction(notify)))
        }
    }
}
