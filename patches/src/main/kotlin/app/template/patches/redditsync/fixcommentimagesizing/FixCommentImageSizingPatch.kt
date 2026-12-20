package app.template.patches.redditsync.fixcommentimagesizing

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.syncit.patches.sync.extension.appearanceSettingsPagePatch
import app.syncit.patches.sync.extension.appearanceSwitch
import app.template.patches.redditsync.fixcommentimagesizing.fingerprints.syncHtmlToSpannedImageTagFingerprint
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction

private val largeEmotesSettingsPatch = resourcePatch {
    dependsOn(appearanceSettingsPagePatch)
    execute {
        appearanceSwitch("morphe_appearance_large_emotes", "Enlarge inline emotes",
            "Show subreddit emotes at 160 dp instead of 42 dp.")
    }
}

/** Remaining independent AfterSync feature; preview, GIF, caption and draw fixes use Sync Up. */
val enlargeInlineEmotesPatch = bytecodePatch(
    name = "Enlarge inline emotes",
    description = "Optionally displays subreddit emotes at 160 dp instead of 42 dp.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch, largeEmotesSettingsPatch)
    compatibleWith(app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible)
    execute {
        val method = syncHtmlToSpannedImageTagFingerprint.method
        val sites = method.instructions.withIndex().filter { (_, ins) ->
            ins.opcode == Opcode.CONST_16 && (ins as? NarrowLiteralInstruction)?.narrowLiteral == 42
        }
        check(sites.size == 1) { "Expected one native emote dp constant" }
        val index = sites.single().index
        val size = method.getInstruction<OneRegisterInstruction>(index).registerA
        method.addInstructions(index + 1, """
            invoke-static {v$size}, Lapp/morphe/extension/syncforreddit/ui/comments/InlineCommentMediaPatch;->emoteSize(I)I
            move-result v$size
        """.trimIndent())
    }
}
