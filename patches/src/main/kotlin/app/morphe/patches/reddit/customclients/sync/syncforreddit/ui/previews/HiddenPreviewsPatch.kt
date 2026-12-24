package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.previews

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import app.morphe.patches.util.requireExtensionMethods
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/previews/HiddenPreviews;"
private const val HIDDEN = "hidden(Lxa/d;)Z"
private const val COVERED = "covered(Landroid/view/View;Z)Z"

private const val CUSTOM_IMAGE_VIEW = "Lcom/laurencedawson/reddit_sync/ui/views/images/CustomImageView;"
private const val THUMBNAIL = "Lcom/laurencedawson/reddit_sync/ui/views/posts/simple/PostThumbnailView;"
private const val MEDIA = "Lkc/a;"

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"
private const val LIST =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncListPreference"
private const val CHECK_BOX =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncCheckBoxPreference"

private const val COVER_KEY = "sync_up_preview_cover"
private const val SPOILERS_KEY = "sync_up_cover_spoilers"

private val COVERS = listOf(
    "solid" to "A solid color, as Sync draws it",
    "blur" to "A blur of the picture (Android 12 and later)",
)

/** The rows, in a category of their own straight after the one holding Sync's NSFW options. */
private val hiddenPreviewsSettingsPatch = resourcePatch(
    description = "Adds the hidden previews' settings to Filters.",
) {
    execute {
        GatheredSettings.gather(
            "Hidden previews",
            "How a hidden NSFW or spoiler preview is drawn",
            ours = listOf(COVER_KEY, SPOILERS_KEY),
            // Sync's own switches that hide a preview at all, without which the two rows of
            // ours do nothing, drawn above them.
            theirs = listOf("nsfw_previews_preference", "selective_nsfw_previews_preference"),
            leads = listOf("nsfw_previews_preference", "selective_nsfw_previews_preference"),
            icon = "outline_eye_hide",
        )

        document("res/xml/cat_filters.xml").use { document ->
            val rows = document.getElementsByTagName("*")
            val nsfw = (0 until rows.length).map { rows.item(it) as Element }
                .firstOrNull { it.getAttribute("android:key") == "nsfw_previews_preference" }
                ?: throw PatchException("Sync no longer has a switch hiding NSFW previews")
            var holder = nsfw.parentNode as Element
            while (holder.tagName != "PreferenceCategory" && holder.parentNode is Element) {
                holder = holder.parentNode as Element
            }

            val category = document.createElement("PreferenceCategory")
            document.createElement(CATEGORY_HEADER).let { header ->
                header.setAttribute("app:categoryTitle", "Hidden previews")
                category.appendChild(header)
            }
            document.createElement(LIST).let { row ->
                row.setAttribute("android:key", COVER_KEY)
                row.setAttribute("android:title", "How a hidden preview is drawn")
                row.setAttribute("android:entries", "@array/${COVER_KEY}_entries")
                row.setAttribute("android:entryValues", "@array/${COVER_KEY}_values")
                row.setAttribute("android:defaultValue", COVERS.first().first)
                row.setAttribute("android:summary", "%s")
                category.appendChild(row)
            }
            document.createElement(CHECK_BOX).let { row ->
                row.setAttribute("android:key", SPOILERS_KEY)
                row.setAttribute("android:title", "Hide spoiler previews too")
                row.setAttribute("android:summary",
                    "A post marked as a spoiler has its preview hidden as NSFW previews are")
                row.setAttribute("android:defaultValue", "false")
                category.appendChild(row)
            }
            holder.parentNode.insertBefore(category, holder.nextSibling)
        }

        document("res/values/arrays.xml").use { document ->
            val resources = document.getElementsByTagName("resources").item(0) as Element
            fun array(name: String, items: List<String>) {
                val array = document.createElement("string-array")
                array.setAttribute("name", name)
                items.forEach {
                    val item = document.createElement("item")
                    item.appendChild(document.createTextNode(it))
                    array.appendChild(item)
                }
                resources.appendChild(array)
            }
            array("${COVER_KEY}_entries", COVERS.map { it.second })
            array("${COVER_KEY}_values", COVERS.map { it.first })
        }
    }
}

@Suppress("unused")
val hiddenPreviewsPatch = bytecodePatch(
    name = "Hidden previews",
    description = "Lets a hidden NSFW preview be drawn as a blur of the picture rather than a " +
            "solid color, and spoiler previews be hidden too, under Settings > Filters.",
    default = true,
) {
    dependsOn(app.unified.credits.attributionPatch)
    category("8. Privacy")

    dependsOn(sharedExtensionPatch, hiddenPreviewsSettingsPatch)

    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$HIDDEN",
            "$EXTENSION_CLASS_DESCRIPTOR->$COVERED",
        )
        Fingerprint(definingClass = EXTENSION_CLASS_DESCRIPTOR, name = "isPatchIncluded")
            .method.returnEarly(true)

        // Where a preview is loaded, Sync's own question of whether it is hidden is answered
        // here, which adds spoilers where the reader asks.
        var asked = 0
        for ((type, name) in listOf(THUMBNAIL to "H", MEDIA to "K")) {
            val method = mutableClassDefBy(type).methods.firstOrNull { it.name == name &&
                it.parameterTypes.size <= 1 }
                ?: throw PatchException("$type has no $name")
            method.instructions.toList().forEachIndexed { at, instruction ->
                val called = (instruction as? FiveRegisterInstruction)
                    ?.let { instruction.getReference<MethodReference>() } ?: return@forEachIndexed
                if (instruction.opcode == Opcode.INVOKE_VIRTUAL && called.definingClass == "Lxa/d;" &&
                    called.name == "Y" && called.parameterTypes.isEmpty() && called.returnType == "Z") {
                    method.replaceInstruction(at,
                        "invoke-static { v${instruction.registerC} }, $EXTENSION_CLASS_DESCRIPTOR->$HIDDEN")
                    asked++
                }
            }
        }
        if (asked < 2) throw PatchException("Sync no longer asks whether a preview is hidden")

        // The color filter Sync covers a hidden picture with: told whether the picture is
        // hidden, which is false where it is blurred instead.
        val filter = mutableClassDefBy(CUSTOM_IMAGE_VIEW).methods.firstOrNull {
            it.name == "getColorFilter" && it.parameterTypes.isEmpty()
        } ?: throw PatchException("$CUSTOM_IMAGE_VIEW has no getColorFilter")
        val list = filter.instructions.toList()
        val at = list.indexOfFirst { instruction ->
            val called = (instruction as? FiveRegisterInstruction)
                ?.let { instruction.getReference<MethodReference>() }
            called != null && called.definingClass == CUSTOM_IMAGE_VIEW && called.name == "i" &&
                called.returnType == "Z"
        }
        if (at < 0 || list.getOrNull(at + 1)?.opcode != Opcode.MOVE_RESULT) {
            throw PatchException("Sync's image no longer asks whether it is hidden")
        }
        val view = (list[at] as FiveRegisterInstruction).registerC
        val answer = (list[at + 1] as OneRegisterInstruction).registerA
        filter.addInstructions(at + 2, """
            invoke-static { v$view, v$answer }, $EXTENSION_CLASS_DESCRIPTOR->$COVERED
            move-result v$answer
        """)
    }
}
