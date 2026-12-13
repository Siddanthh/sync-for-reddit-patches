/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */

package app.mix.patches.reddit.sync.discussions

import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.mix.patches.reddit.sync.shared.Constants.COMPATIBILITY_SYNC
import app.mix.patches.reddit.sync.shared.PostsRequestConstructorFingerprint
import app.mix.patches.reddit.sync.shared.postsUrlResultIndex
import app.mix.patches.reddit.sync.shared.stringFieldOfParameter
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction

private const val EXTENSION_CLASS = "Lapp/mix/extension/syncforreddit/links/OtherDiscussions;"

@Suppress("unused")
val fixOtherDiscussionsPatch = patch(
    name = "Fix Other discussions",
    description = "Uses Reddit search for Other discussions and applies the selected sort.",
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(COMPATIBILITY_SYNC)
    dependsOn(sharedExtensionPatch)

    execute {
        PostsRequestConstructorFingerprint.method.apply {
            val cursorField = stringFieldOfParameter(5)
            val urlResultIndex = postsUrlResultIndex()
            addInstructions(
                urlResultIndex + 1,
                """
                move-object/from16 t0, p3
                move-object/from16 t1, p6
                iget-object t1, t1, $cursorField
                move-object/from16 t2, p4
                invoke-static {v3, t0, t1, t2}, $EXTENSION_CLASS->rewriteUrl(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)Ljava/lang/String;
                move-result-object v3
                """,
            )
        }

        SortDialogSelectionFingerprint.method.apply {
            val eventConstructor = indexOfFirstInstructionOrThrow {
                getReference<MethodReference>()?.let {
                    it.name == "<init>" && it.parameterTypes == listOf(
                        "Ljava/lang/String;",
                        "Ljava/lang/String;",
                    )
                } == true
            }
            val call = getInstruction<FiveRegisterInstruction>(eventConstructor)
            val eventType = call.getReference<MethodReference>()!!
            check(call.registerCount == 3) { "Unexpected sort event constructor" }
            replaceInstruction(
                eventConstructor,
                "invoke-direct {v${call.registerC}, p1, p1}, $eventType",
            )
        }
    }
}
