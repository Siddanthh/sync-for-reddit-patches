/*
 * Adapted from TheLastWallaby/revanced-redditsync and Sync Up (GPLv3).
 * See CREDITS.md and notices/revanced-redditsync-main.
 */
package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.video

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.getReference
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val PLAYER = "Lcom/laurencedawson/reddit_sync/ui/views/video/CustomExoPlayerView;"
private const val MEDIA_SOURCE = "Lcom/google/android/exoplayer2/source/MediaSource;"
private const val VIDEO_LINKS = "Lapp/mix/extension/syncforreddit/media/video/RedditVideoLinkExtension;"

/** Switch the final sources, not the three independent URL builders or the ID reader. */
@Suppress("unused")
val playDashVideoPatch = bytecodePatch(
    name = "Play Reddit videos that have no HLS playlist",
    description = "Plays a Reddit video from its DASH manifest rather than its HLS playlist. " +
        "Some videos have no playlist at all and answer COULD NOT LOAD VIDEO while downloading perfectly; those play with this on.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    dependsOn(redditVideoPathPatch)
    category("2. Media")
    compatibleWith(*SyncForRedditCompatible)
    execute {
        val player = mutableClassDefBy(PLAYER)
        val setSource = player.methods.single {
            it.name == "setSource" && it.parameterTypes == listOf("Ljava/lang/String;", "Z", "Z") && it.returnType == "V"
        }
        val init = player.methods.single {
            it.name == "initPlayer" && it.parameterTypes == listOf("Z") && it.returnType == "V"
        }
        val autoplay = Fingerprint(
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
            parameters = listOf("Ljava/lang/String;"),
            returnType = MEDIA_SOURCE,
            custom = { _, cls -> cls.sourceFile == "ExoplayerUtils.java" },
        ).method
        val store = setSource.implementation!!.instructions.first()
        check(store.opcode == Opcode.IPUT_OBJECT &&
            store.getReference<FieldReference>()?.name == "mSource") { "Unsupported video source setter" }
        for (method in listOf(init, autoplay)) {
            val refs = method.implementation!!.instructions.mapNotNull { it.getReference<MethodReference>() }
            check(refs.any { it.definingClass.endsWith("/DashMediaSource\$Factory;") && it.name == "createMediaSource" } &&
                refs.any { it.definingClass.endsWith("/HlsMediaSource\$Factory;") && it.name == "createMediaSource" }) {
                "Native DASH and HLS playback branches are required"
            }
        }
        setSource.addInstructions(0, """
            invoke-static/range {p1 .. p1}, $VIDEO_LINKS->playbackSource(Ljava/lang/String;)Ljava/lang/String;
            move-result-object p1
        """.trimIndent())
        // The archive progressive-media hook modifies a later factory branch, not this input.
        autoplay.addInstructions(0, """
            invoke-static/range {p0 .. p0}, $VIDEO_LINKS->playbackSource(Ljava/lang/String;)Ljava/lang/String;
            move-result-object p0
        """.trimIndent())
    }
}
