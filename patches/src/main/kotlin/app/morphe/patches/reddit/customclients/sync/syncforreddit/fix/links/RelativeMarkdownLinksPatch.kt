/*
 * Derived from wchill/Patcheddit. See notices/patcheddit-main.
 */
package app.morphe.patches.reddit.customclients.sync.syncforreddit.fix.links

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import com.android.tools.smali.dexlib2.AccessFlags

private object HtmlParser : Fingerprint(
    returnType = "V",
    strings = listOf("http://www.ccil.org/~cowan/tagsoup/properties/schema"),
    custom = { method, _ ->
        AccessFlags.STATIC.isSet(method.accessFlags) &&
            method.parameterTypes.size == 3 &&
            method.parameterTypes.last().toString() == "Ljava/lang/String;" &&
            method.parameterTypes.take(2).none { it.toString() in listOf("J", "D") }
    },
)

@Suppress("unused")
val relativeMarkdownLinksPatch = bytecodePatch(
    name = "Repair relative Markdown links",
    description = "Repairs malformed user and subreddit links before Sync parses HTML.",
    default = false,
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(SyncForRedditFreeCompatible)
    dependsOn(sharedExtensionPatch)
    execute {
        HtmlParser.method.addInstructions(0, """
            invoke-static/range {p2 .. p2}, Lapp/morphe/extension/shared/fixes/links/RelativeMarkdownLinks;->repairHtml(Ljava/lang/String;)Ljava/lang/String;
            move-result-object t0
            move-object/16 p2, t0
        """.trimIndent())
    }
}
