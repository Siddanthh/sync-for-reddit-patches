package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.links

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink.enableRoute
import app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.slink.linkRouterPatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/links/EscapedLinks;"

private const val CLEAN_METHOD = "clean(Ljava/lang/String;)Ljava/lang/String;"

@Suppress("unused")
val fixEscapedLinksPatch = bytecodePatch(
    name = "Fix links broken by Reddit's escaping",
    description = "Opens a link whose address contains an underscore or other punctuation. " +
            "Reddit escapes those in the text it hands out, and Sync builds the link with the " +
            "backslashes still in it, so the link leads nowhere. Normalizes equivalent Reddit URLs while preserving signed media parameters.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("6. Text")

    dependsOn(sharedExtensionPatch, linkRouterPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        enableRoute("normalizeReddit")
        // Sync build 23033 only classifies its synthetic ?is_gallery=true URL by default.
        // This hook uses the shared normalized URL rather than adding a second router.
        Fingerprint(
            definingClass = "Ly7/c;",
            name = "q",
            returnType = "Z",
            parameters = listOf("Ljava/lang/String;"),
            strings = listOf("https://www.reddit.com/r/", "?is_gallery=true"),
            accessFlags = listOf(AccessFlags.PUBLIC, AccessFlags.STATIC),
        ).method.apply {
            if (implementation!!.registerCount < 2) throw PatchException("Unsupported Sync gallery classifier")
            val first = implementation!!.instructions.first()
            addInstructions(0, """
                invoke-static/range {p0 .. p0}, Lapp/morphe/extension/syncforreddit/LinkNormalizer;->isGalleryLink(Ljava/lang/String;)Z
                move-result v0
                if-eqz v0, :original
                return v0
            """.trimIndent(), ExternalLabel("original", first))
        }
        buildBodyFromMarkdownFingerprint.method.apply {
            // The raw text is the second of the two it is given. Named by its register rather
            // than as a parameter, since the assembler refuses a call written against one.
            val registers = implementation!!.registerCount
            val markdown = registers - 1
            if (markdown > 15) {
                throw PatchException("The text is in v$markdown, which a call cannot reach")
            }

            addInstructions(
                0,
                """
                    invoke-static { v$markdown }, $EXTENSION_CLASS_DESCRIPTOR->$CLEAN_METHOD
                    move-result-object v$markdown
                """
            )
        }
    }
}
