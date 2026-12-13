package app.syncit.patches.sync.comments

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.patch.stringOption
import app.mix.patches.reddit.sync.shared.configureNumber
import app.morphe.patcher.util.getReference
import app.syncit.patches.sync.Constants.SYNC_FOR_REDDIT
import app.syncit.patches.sync.extension.sharedExtensionPatch
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/syncit/extension/CommentActivityBadges;"

@Suppress("unused")
val commentActivityPatch = patch(
    name = "Show commenter's top subreddits",
    default = false,
    description = "Shows 1 to 5 communities based on recent public Arctic Shift activity. Defaults to 3."
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(SYNC_FOR_REDDIT)

    dependsOn(sharedExtensionPatch)

    val count = stringOption(
        "activity-count", "3", null, "Subreddits per commenter",
        "Show between 1 and 5 top subreddits. Defaults to 3.", false,
    )
    val hours = stringOption(
        "activity-cache-hours", "24", null, "Activity cache lifetime",
        "Keep successful lookups in memory for 1 to 168 hours. Defaults to 24.", false,
    )

    execute {
        configureNumber(EXTENSION_CLASS_DESCRIPTOR, "activityCount", count.value, 3, 1..5)
        configureNumber(EXTENSION_CLASS_DESCRIPTOR, "cacheHours", hours.value, 24, 1..168)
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
