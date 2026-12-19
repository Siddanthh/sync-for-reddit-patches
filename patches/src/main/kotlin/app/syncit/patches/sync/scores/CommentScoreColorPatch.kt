package app.syncit.patches.sync.scores

import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.syncit.patches.sync.Constants.SYNC_FOR_REDDIT
import app.syncit.patches.sync.extension.sharedExtensionPatch
import app.syncit.patches.sync.extension.runtimeSettingsPatch
import app.syncit.patches.sync.extension.appearanceSwitch
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

@Suppress("unused")
val commentScoreColorPatch = patch(
    name = "Color comment scores",
    default = true,
    description = "Colors a comment's score number orange when positive and purple when negative. " +
            "The more points a comment has, the stronger the color. The word points keeps the normal " +
            "text color. Hidden scores are left alone."
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(SYNC_FOR_REDDIT)

    dependsOn(sharedExtensionPatch, runtimeSettingsPatch)

    execute {
        appearanceSwitch("morphe_appearance_comment_scores", "Color comment scores", "Tint positive and negative comment scores.")
        val method = commentScoreFingerprint.method
        val instructions = method.implementation!!.instructions.toList()

        // The score is built as "<n> point" or "<n> points" and appended as one piece.
        val pointsText = instructions.indexOfFirst { instruction ->
            instruction.getReference<StringReference>()?.string == " point"
        }
        check(pointsText >= 0) { "Could not find where the comment score is built." }

        // The parent and the current comment have the same type. Read the actual receiver.
        val model = (pointsText - 1 downTo 0).firstNotNullOfOrNull { at ->
            val op = instructions[at]
            val ref = op.getReference<MethodReference>()
            if (ref?.definingClass == "Lxa/d;" && ref.name == "L0" &&
                ref.returnType == "I" && ref.parameterTypes.isEmpty()) {
                when (op) {
                    is RegisterRangeInstruction -> op.startRegister
                    is FiveRegisterInstruction -> op.registerC
                    else -> null
                }
            } else null
        } ?: error("Missing comment score receiver")
        method.colorScore(scoreSite(instructions, pointsText), "v$model", comment = true)
    }
}
