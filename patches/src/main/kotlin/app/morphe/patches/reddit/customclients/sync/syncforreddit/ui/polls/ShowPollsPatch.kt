package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.polls

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.mix.patches.reddit.sync.shared.enableSyncHook
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.rich.richContent
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/polls/Polls;"

private const val NOTICE_METHOD = "notice(Lorg/json/JSONObject;)V"

@Suppress("unused")
val showPollsPatch = bytecodePatch(
    name = "Show polls",
    description = "Shows poll choices, results and closing time with a link to vote.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("6. Text")

    dependsOn(postBodyHook, richContent)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        postParserFingerprint.method.apply {
            // Read the post where the parser first reads it itself, which is the id it keys the
            // row on. Anchoring there rather than at the start of the method settles two things
            // at once: every path that reaches it is a post actually being parsed, the method
            // having already turned back for the kinds it does not handle, and the register
            // holding the post is the one that instruction is about to read it out of. The
            // parameter it arrived in cannot be used — a call written against p2 is refused by
            // the assembler, which builds a method of its own around the instruction.
            val read = indexOfFirstInstructionOrThrow {
                val reference = getReference<MethodReference>()
                reference?.definingClass == "Lorg/json/JSONObject;" && reference.name == "getString"
            }

            val post = getInstruction<FiveRegisterInstruction>(read).registerC
            if (post > 15) {
                throw PatchException("The post is read out of v$post, which a call cannot reach")
            }

            addInstructions(
                read,
                "invoke-static { v$post }, $EXTENSION_CLASS_DESCRIPTOR->$NOTICE_METHOD"
            )
        }
        enableSyncHook("Polls")
    }
}
