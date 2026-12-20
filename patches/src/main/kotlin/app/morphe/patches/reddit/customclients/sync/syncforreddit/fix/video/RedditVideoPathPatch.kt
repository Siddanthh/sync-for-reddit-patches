package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.video

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import com.android.tools.smali.dexlib2.AccessFlags

private const val VIDEO_LINKS = "Lapp/mix/extension/syncforreddit/media/video/RedditVideoLinkExtension;"

/** Shared by video links and comment-video previews. The native ID reader has exactly one writer. */
internal val redditVideoPathPatch = bytecodePatch {
    dependsOn(sharedExtensionPatch)
    execute {
        val method = Fingerprint(
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
            parameters = listOf("Ljava/lang/String;"),
            returnType = "Ljava/lang/String;",
            strings = listOf("/HLSPlaylist.m3u8", "/DASHPlaylist.mpd", "/DASH_9_6_M"),
            custom = { _, classDef -> classDef.sourceFile == "LinkHandler.java" },
        ).method
        method.addInstructionsWithLabels(
            0, """
                invoke-static/range {p0 .. p0}, $VIDEO_LINKS->videoPath(Ljava/lang/String;)Ljava/lang/String;
                move-result-object v0
                if-eqz v0, :native
                return-object v0
            """.trimIndent(), ExternalLabel("native", method.getInstruction(0)),
        )
    }
}
