package app.syncit.patches.sync.comments

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.syncit.patches.sync.Constants.SYNC_FOR_REDDIT
import app.syncit.patches.sync.extension.sharedExtensionPatch
import app.syncit.patches.sync.extension.runtimeSettingsPatch
import app.syncit.patches.sync.extension.appearanceSwitch
import app.syncit.patches.sync.extension.activityList
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/syncit/extension/CommentActivityBadges;"

@Suppress("unused")
val commentActivityPatch = patch(
    name = "Show commenter's top subreddits",
    default = true,
    description = "Shows 1 to 5 communities based on recent public Arctic Shift activity. Defaults to 3."
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(SYNC_FOR_REDDIT)

    dependsOn(sharedExtensionPatch, runtimeSettingsPatch)

    execute {
        appearanceSwitch("morphe_appearance_comment_activity", "Show commenter's top subreddits", "Look up recent public activity on Arctic Shift. Sends the commenter's username only when enabled.", activity = true)
        activityList("morphe_appearance_activity_count", "Subreddits per commenter", "3",
            (1..5).map { it.toString() }, (1..5).map { it.toString() })
        activityList("morphe_appearance_activity_cache", "Activity cache lifetime", "24",
            listOf("1", "6", "12", "24", "48", "72", "168"),
            listOf("1 hour", "6 hours", "12 hours", "24 hours", "2 days", "3 days", "7 days"))
        val method = commentHeaderFingerprint.method
        val instructions = method.implementation!!.instructions.toList()

        // The header is drawn once the builder is finished. Annotate right after that.
        val drawIndex = instructions.indexOfFirst { instruction ->
            val reference = instruction.getReference<MethodReference>()
            reference?.definingClass == "Loc/b;" &&
                    reference.name == "F" &&
                    reference.parameterTypes.isEmpty() &&
                    reference.returnType == "V"
        }
        check(drawIndex >= 0) { "Could not find where the comment header is drawn." }

        method.addInstructions(
            drawIndex + 1,
            """
                invoke-virtual {p1}, Lxa/d;->e()Ljava/lang/String;
                move-result-object t0
                invoke-static {p0, t0}, $EXTENSION_CLASS_DESCRIPTOR->annotate(Landroid/widget/TextView;Ljava/lang/String;)V
            """
        )
    }
}
