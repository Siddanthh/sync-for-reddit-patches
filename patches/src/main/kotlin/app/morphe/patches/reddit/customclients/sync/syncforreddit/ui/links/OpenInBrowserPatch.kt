package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.links

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.openExternallyFingerprint
import app.morphe.patches.util.requireExtensionMethods
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

private const val EXT = "Lapp/morphe/extension/syncforreddit/ui/links/OpenInBrowser;"
private const val ROUTE = "route(Landroid/content/Context;Landroid/content/Intent;)Landroid/content/Intent;"
private const val AIM_TAB = "aimTab(Landroid/content/Context;Landroid/net/Uri;Landroid/content/Intent;)Z"

private val customTabFingerprint = Fingerprint(
    definingClass = "Ly7/a;",
    name = "W",
    parameters = listOf("Landroid/content/Context;", "Ljava/lang/String;"),
    returnType = "V",
    strings = listOf("com.google.android.apps.chrome.EXTRA_OPEN_NEW_INCOGNITO_TAB"),
)

// Android 11+ filters package-manager results. Declare only the two web schemes.
private val browserVisibilityPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            val root = document.documentElement
            val queries = root.getElementsByTagName("queries").item(0) as? Element
                ?: document.createElement("queries").also { node ->
                    root.insertBefore(node, root.getElementsByTagName("application").item(0))
                }
            fun Element.childrenOf(tag: String): List<Element> =
                getElementsByTagName(tag).let { nodes ->
                    (0 until nodes.length).mapNotNull { nodes.item(it) as? Element }
                }

            for (scheme in listOf("https", "http")) {
                val already = queries.childrenOf("intent").any { intent ->
                    intent.childrenOf("action").any { it.getAttribute("android:name") == "android.intent.action.VIEW" } &&
                    intent.childrenOf("category").any { it.getAttribute("android:name") == "android.intent.category.BROWSABLE" } &&
                    intent.childrenOf("data").any {
                        it.getAttribute("android:scheme") == scheme && !it.hasAttribute("android:host")
                    }
                }
                if (already) continue
                val intent = document.createElement("intent")
                fun append(tag: String, attribute: String, value: String) {
                    intent.appendChild(document.createElement(tag).apply { setAttribute(attribute, value) })
                }
                append("action", "android:name", "android.intent.action.VIEW")
                append("category", "android:name", "android.intent.category.BROWSABLE")
                append("data", "android:scheme", scheme)
                queries.appendChild(intent)
            }
        }
    }
}

@Suppress("unused")
val openInBrowserPatch = bytecodePatch(
    name = "Fix Open in browser",
    description = "Prevents external web links from opening Sync again, preserving native browser and custom-tab routes.",
    default = true,
) {
    category("5. Interface")
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch, browserVisibilityPatch)
    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods("$EXT->$ROUTE", "$EXT->$AIM_TAB")

        // Use the same X fingerprint as the existing custom-feed/mirror rewrite.
        // Only change the completed intent, after those entry hooks run.
        val outside = openExternallyFingerprint.method
        val start = outside.indexOfFirstInstructionOrThrow {
            opcode == Opcode.INVOKE_STATIC &&
                getReference<MethodReference>()?.toString() ==
                "Ly7/a;->c0(Landroid/content/Context;Landroid/content/Intent;)V"
        }
        val call = outside.getInstruction<FiveRegisterInstruction>(start)
        if (call.registerCount != 2 || call.registerC == call.registerD) {
            throw PatchException("Unexpected external browser starter")
        }

        val customTab = customTabFingerprint.method
        val launches = customTab.indexOfFirstInstructionOrThrow {
            opcode == Opcode.INVOKE_VIRTUAL &&
                getReference<MethodReference>()?.toString() ==
                "Ls/d;->a(Landroid/content/Context;Landroid/net/Uri;)V"
        }
        val launch = customTab.getInstruction<FiveRegisterInstruction>(launches)
        // v2 is dead here in the supported APK (only used above for the incognito extra).
        // Refuse an unfamiliar register layout rather than clobber a live register.
        if (customTab.implementation!!.registerCount != 6 ||
            launch.registerCount != 3 || launch.registerC != 0 ||
            launch.registerD != 4 || launch.registerE != 1 ||
            customTab.getInstruction(launches + 1).opcode !in
                listOf(Opcode.GOTO, Opcode.GOTO_16, Opcode.GOTO_32)
        ) throw PatchException("Unexpected custom-tab launch layout")

        // Validate both launch sites before modifying either.
        outside.addInstructionsWithLabels(
            start,
            """
                invoke-static { v${call.registerC}, v${call.registerD} }, $EXT->$ROUTE
                move-result-object v${call.registerD}
                if-nez v${call.registerD}, :native_launch
                return-void
            """,
            ExternalLabel("native_launch", outside.getInstruction(start)),
        )
        customTab.addInstructionsWithLabels(
            launches,
            """
                iget-object v2, v0, Ls/d;->a:Landroid/content/Intent;
                invoke-static { p0, v1, v2 }, $EXT->$AIM_TAB
                move-result v2
                if-nez v2, :handled
            """,
            ExternalLabel("handled", customTab.getInstruction(launches + 1)),
        )
    }
}
