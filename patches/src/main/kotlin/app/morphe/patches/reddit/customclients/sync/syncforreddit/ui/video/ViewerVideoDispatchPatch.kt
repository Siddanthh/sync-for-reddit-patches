package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.video

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.PLAYS_IT_PLAINLY
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.THE_VIEWER
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.viewerDispatchFingerprint
import app.morphe.patches.util.requireExtensionMethods
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

internal const val VIEWER_ROUTE = "Lapp/morphe/extension/syncforreddit/ui/video/ViewerVideoRoute;"

internal val viewerVideoDispatchPatch = bytecodePatch(
    description = "Shares direct native video playback between mirror and GIF features.",
) {
    compatibleWith(*SyncForRedditCompatible)
    dependsOn(sharedExtensionPatch)
    execute {
        requireExtensionMethods("$VIEWER_ROUTE->source(Ljava/lang/String;)Ljava/lang/String;")
        viewerDispatchFingerprint.method.apply {
            val code = implementation!!.instructions.toList()
            if (!code.any { it.getReference<StringReference>()?.string == "Detected reddit streaming video" } ||
                !code.any { it.opcode == Opcode.INVOKE_DIRECT &&
                    it.getReference<MethodReference>()?.let { ref ->
                        ref.definingClass == THE_VIEWER && ref.name == PLAYS_IT_PLAINLY &&
                            ref.parameterTypes == listOf("Ljava/lang/String;") && ref.returnType == "V"
                    } == true }) {
                throw PatchException("Sync's native viewer playback route has changed")
            }
            addInstructionsWithLabels(0, """
                move-object/from16 v1, p0
                move-object/from16 v0, p1
                invoke-static { v0 }, $VIEWER_ROUTE->source(Ljava/lang/String;)Ljava/lang/String;
                move-result-object v0
                if-eqz v0, :native
                invoke-direct { v1, v0 }, $THE_VIEWER->$PLAYS_IT_PLAINLY(Ljava/lang/String;)V
                return-void
            """, ExternalLabel("native", getInstruction(0)))
        }
    }
}
