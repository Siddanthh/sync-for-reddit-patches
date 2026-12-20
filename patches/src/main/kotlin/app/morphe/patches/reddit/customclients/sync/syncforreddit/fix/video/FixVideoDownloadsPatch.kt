/*
 * Adapted from TheLastWallaby/revanced-redditsync (GPL-3.0) and the original video download fix.
 * See notices/revanced-redditsync-main and CREDITS.md.
 */
package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.video

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val DOWNLOAD_MANIFEST = "Lapp/morphe/extension/syncforreddit/FixRedditVideoDownloadPatch;"
private const val VIDEO_REQUEST = "Lr8/g;"
private const val VIDEO_DESCRIPTION = "Lo8/h;"
private const val NETWORK = "Lcom/android/volley/NetworkResponse;"
private const val CACHE_ENTRY = "Lcom/android/volley/Cache\$Entry;"
private const val VOLLEY_RESPONSE = "Lcom/android/volley/Response;"
private const val VOLLEY_ERROR = "Lcom/android/volley/VolleyError;"

@Suppress("unused")
val fixVideoDownloadsPatch = bytecodePatch(
    name = "Fix video downloads",
    description = "Handles namespaced DASH manifests and missing bandwidth, preserves video and audio tracks, and avoids the broken native parser.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("2. Media")
    dependsOn(sharedExtensionPatch)
    compatibleWith(*SyncForRedditCompatible)

    execute {
        val parse = parseRedditVideoNetworkResponseFingerprint.method
        val code = parse.implementation!!.instructions
        val refs = code.mapNotNull { (it as? ReferenceInstruction)?.reference as? MethodReference }
        val strings = code.mapNotNull { ((it as? ReferenceInstruction)?.reference as? StringReference)?.string }
        // Verify the native request, description constructor and cache/response calls before
        // using stock registers or building a replacement result.
        if (parse.definingClass != VIDEO_REQUEST || parse.implementation!!.registerCount != 10 ||
            parse.parameterTypes != listOf(NETWORK) || parse.returnType != VOLLEY_RESPONSE ||
            !strings.containsAll(listOf("AdaptationSet", "DASH_audio")) ||
            refs.none { it.toString() == "$VIDEO_DESCRIPTION-><init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V" } ||
            refs.none { it.toString() == "Ld9/a;->a(${NETWORK}J)$CACHE_ENTRY" } ||
            refs.none { it.toString() == "$VOLLEY_RESPONSE->success(Ljava/lang/Object;$CACHE_ENTRY)$VOLLEY_RESPONSE" }) {
            throw PatchException("Unsupported Sync video manifest parser")
        }

        // All layouts verified; answer from the helper before Sync's own loop runs; its result returns directly.
        parse.addInstructions(0, """
            iget-object v0, p1, $NETWORK->data:[B
            invoke-virtual {p0}, Lcom/android/volley/Request;->getUrl()Ljava/lang/String;
            move-result-object v1
            invoke-static {v0, v1}, $DOWNLOAD_MANIFEST->links([BLjava/lang/String;)[Ljava/lang/String;
            move-result-object v0
            if-nez v0, :links
            new-instance v0, Lcom/android/volley/ParseError;
            invoke-direct {v0}, Lcom/android/volley/ParseError;-><init>()V
            invoke-static {v0}, $VOLLEY_RESPONSE->error($VOLLEY_ERROR)$VOLLEY_RESPONSE
            move-result-object v0
            return-object v0
            :links
            const/4 v1, 0x0
            aget-object v2, v0, v1
            const/4 v1, 0x1
            aget-object v3, v0, v1
            new-instance v0, $VIDEO_DESCRIPTION
            iget-object v1, p0, $VIDEO_REQUEST->c:Ljava/lang/String;
            invoke-direct {v0, v1, v2, v3}, $VIDEO_DESCRIPTION-><init>(Ljava/lang/String;Ljava/lang/String;Ljava/lang/String;)V
            if-nez v2, :cache
            const/4 v1, 0x0
            iput-object v1, v0, $VIDEO_DESCRIPTION->a:Ljava/lang/String;
            :cache
            const-wide/32 v1, 0x36ee80
            invoke-static {p1, v1, v2}, Ld9/a;->a(${NETWORK}J)$CACHE_ENTRY
            move-result-object v1
            invoke-static {v0, v1}, $VOLLEY_RESPONSE->success(Ljava/lang/Object;$CACHE_ENTRY)$VOLLEY_RESPONSE
            move-result-object v0
            return-object v0
        """.trimIndent())
    }
}
