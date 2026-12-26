package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.missing

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.gallery.galleryResponseHook
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.viewerDispatchFingerprint
import app.morphe.patches.util.requireExtensionMethods
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val EXT = "Lapp/morphe/extension/syncforreddit/ui/missing/MissingMedia;"
private const val ALBUMS = "Lapp/morphe/extension/syncforreddit/ui/missing/MissingAlbums;"
private const val VIEWER = "Lcom/laurencedawson/reddit_sync/ui/fragments/ImageViewerFragment;"
private const val PEEK = "Lcom/laurencedawson/reddit_sync/ui/fragment_dialogs/ImagePeekDialogFragment;"
private const val ALBUM = "Lcom/laurencedawson/reddit_sync/ui/activities/media/MultiImageActivity;"
private const val FAILED = "failed(Ljava/lang/Object;Ljava/lang/String;I)V"
private const val LOADING = "loading(Ljava/lang/Object;Ljava/lang/String;)V"
private const val WORDING = "wording(Landroid/app/Activity;Ljava/lang/String;)Ljava/lang/String;"

private val viewerError = Fingerprint(
    definingClass = VIEWER, name = "q4", returnType = "V",
    parameters = listOf("Ljava/lang/String;", "I"), strings = listOf("Errors", "ImageViewer"),
)
private val peekError = Fingerprint(
    definingClass = PEEK, name = "X3", returnType = "V",
    parameters = listOf("Ljava/lang/String;", "I"),
)
private val peekLoad = Fingerprint(
    definingClass = PEEK, name = "V3", returnType = "V", parameters = listOf("Ljava/lang/String;"),
)
private val plainVideoLoad = Fingerprint(
    definingClass = VIEWER, name = "J4", returnType = "V", parameters = listOf("Ljava/lang/String;"),
)
private val albumError = Fingerprint(
    definingClass = ALBUM, name = "y1", returnType = "V", parameters = emptyList(),
    strings = listOf("Error loading album"),
)

@Suppress("unused")
val missingMediaPatch = bytecodePatch(
    name = "Say why media is missing",
    description = "Explains recognized Reddit, RedGifs, Imgur and Streamable media failures without changing recovery.",
    default = true,
) {
    category("2. Media")
    compatibleWith(*SyncForRedditCompatible)
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch, galleryResponseHook)

    execute {
        requireExtensionMethods("$EXT->$FAILED", "$EXT->$LOADING", "$ALBUMS->$WORDING")
        // Validate all native targets before adding hooks.
        val errors = listOf(viewerError, peekError).map { fingerprint ->
            if (fingerprint.classDef.fields.none {
                    it.name == "mErrorMessage" && it.type == "Landroid/widget/TextView;"
                }) throw PatchException("Missing native media error label")
            fingerprint.method
        }
        val loaders = listOf(viewerDispatchFingerprint.method, peekLoad.method, plainVideoLoad.method)
        val albumMethod = albumError.method
        val words = albumMethod.indexOfFirstInstructionOrThrow {
            opcode == Opcode.CONST_STRING && getReference<StringReference>()?.string == "Error loading album"
        }
        val register = albumMethod.getInstruction<OneRegisterInstruction>(words).registerA
        val self = albumMethod.implementation!!.registerCount - 1
        if (register > 15 || self > 15 || register == self)
            throw PatchException("Unexpected gallery error registers")

        Fingerprint(definingClass = EXT, name = "isPatchIncluded", returnType = "Z", parameters = emptyList())
            .method.returnEarly(true)

        errors.forEach { method ->
            method.addInstructions(0, "invoke-static/range { p0 .. p2 }, $EXT->$FAILED")
        }
        loaders.forEach { method ->
            // J4 also covers early returns through the shared GIF/mirror video dispatch.
            method.addInstructions(0, "invoke-static/range { p0 .. p1 }, $EXT->$LOADING")
        }
        albumMethod.addInstructions(words + 1, """
            invoke-static { v$self, v$register }, $ALBUMS->$WORDING
            move-result-object v$register
        """)
    }
}
