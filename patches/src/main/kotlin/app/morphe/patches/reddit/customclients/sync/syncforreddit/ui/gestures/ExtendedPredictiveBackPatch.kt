package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.gestures

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.getReference
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.SyncForRedditCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.swipe.applicationStartsFingerprint
import app.morphe.patches.util.requireExtensionMethods
import app.morphe.patches.reddit.customclients.sync.syncforreddit.settings.GatheredSettings
import org.w3c.dom.Element


private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/gestures/PredictiveBack;"

private const val WATCH_METHOD = "watch(Landroid/app/Application;)V"

private const val WINDOWS_CLASS_DESCRIPTOR =
    "Lapp/morphe/extension/syncforreddit/ui/gestures/BackWindows;"

private const val DIALOG_SHOWN = "dialogShown(Landroid/app/Dialog;)V"

private const val NOTE_CANCELABLE = "noteCancelable(Landroid/app/Dialog;Z)V"

private const val NOTE_BUILDER = "noteBuilder(Ljava/lang/Object;Z)V"

/** The builders whose dialogs this cannot otherwise see being told whether back closes them. */
private val BUILDERS = setOf(
    "Landroid/app/AlertDialog\$Builder;", "Landroidx/appcompat/app/b\$a;",
    "Lcom/google/android/material/dialog/MaterialAlertDialogBuilder;",
)

private const val POPUP_SHOWN = "popupShown(Landroid/widget/PopupWindow;)V"

/** The framework's dialogs, which everything showing a dialog extends. */
private val FRAMEWORK_DIALOGS = setOf(
    "Landroid/app/Dialog;", "Landroid/app/AlertDialog;", "Landroid/app/ProgressDialog;",
    "Landroid/app/DatePickerDialog;", "Landroid/app/TimePickerDialog;",
)

private const val POPUP_WINDOW = "Landroid/widget/PopupWindow;"

private const val SETTING_KEY = "sync_up_predictive_back_style"

/** How a back gesture is drawn, each as stored and as it reads. */
private val STYLES = listOf(
    "off" to "Off",
    "shrink" to "Shrink the post, with the feed beside it",
    "slide" to "Slide the post away, with the feed beneath it",
)

/** Keep the new animations off until selected. */
private const val DEFAULT_STYLE = "off"

/** One choice in the Predictive back category: its key, its title, its choices, and its default. */
private class BackChoice(
    val key: String,
    val title: String,
    val choices: List<Pair<String, String>>,
    val default: String,
)

/** How each kind of thing back closes is drawn, each its own row, the post's first. */
private val CHOICES = listOf(
    BackChoice(SETTING_KEY, "Swiping back from a post", STYLES, DEFAULT_STYLE),
    BackChoice(
        "sync_up_predictive_back_screens", "Swiping back from other screens",
        listOf(
            "off" to "Off",
            "shrink" to "Shrink the screen, with the one beneath beside it",
            "slide" to "Slide the screen away, with the one beneath it",
        ),
        "off",
    ),
    BackChoice(
        "sync_up_predictive_back_inside", "Going back inside the main screen",
        listOf("off" to "Off", "on" to "Shrink and fade during a feed or tab change"), "off",
    ),
    BackChoice(
        "sync_up_predictive_back_sheets", "Sheets",
        listOf("off" to "Off", "on" to "Slide down with your finger"), "off",
    ),
    BackChoice(
        "sync_up_predictive_back_menus", "Menus and popups",
        listOf("off" to "Off", "on" to "Shrink toward the button they came from"), "off",
    ),
    BackChoice(
        "sync_up_predictive_back_dialogs", "Dialogs",
        listOf("off" to "Off", "on" to "Shrink toward their middle"), "off",
    ),

)

private const val CATEGORY_HEADER =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.CategoryHeaderPreference"

private const val LIST =
    "com.laurencedawson.reddit_sync.ui.preferences.defaults.SyncListPreference"

/**
 * The choice of how a back gesture is drawn, in a category of its own straight after Sync's Gestures, since Sync
 * hides whole categories of the General screen in tablet mode. Each animation is opt-in.
 */
internal val predictiveBackSettingsPatch = resourcePatch(
    description = "Adds the choice of how a back gesture is drawn.",
) {
    execute {
        GatheredSettings.gather(
            "Predictive back",
            "What the back gesture shows as it is drawn",
            ours = CHOICES.map { it.key },
            icon = "outline_arrow_back_24",
        )

        document("res/xml/cat_general.xml").use { document ->
            val headers = document.getElementsByTagName(CATEGORY_HEADER)
            val gestures = (0 until headers.length).map { headers.item(it) as Element }
                .firstOrNull { it.getAttribute("app:categoryTitle") == "Gestures" }
                ?.parentNode as? Element


            val category = document.createElement("PreferenceCategory")
            val header = document.createElement(CATEGORY_HEADER)
            header.setAttribute("app:categoryTitle", "Predictive back")
            category.appendChild(header)
            CHOICES.forEach { choice ->
                val row = document.createElement(LIST)
                row.setAttribute("android:key", choice.key)
                row.setAttribute("android:title", choice.title)
                row.setAttribute("android:summary", "%s")
                row.setAttribute("android:entries", "@array/${choice.key}_entries")
                row.setAttribute("android:entryValues", "@array/${choice.key}_values")
                row.setAttribute("android:defaultValue", choice.default)
                category.appendChild(row)
            }
            if (gestures != null) gestures.parentNode.insertBefore(category, gestures.nextSibling)
            else document.documentElement.appendChild(category)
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
            CHOICES.forEach { choice ->
                array("${choice.key}_entries", choice.choices.map { it.second })
                array("${choice.key}_values", choice.choices.map { it.first })
            }
        }
    }
}

internal val extendedPredictiveBackPatch = bytecodePatch(
    description = "Optional screen and window animations using the existing predictive-back coordinator.",
) {
    dependsOn(sharedExtensionPatch, predictiveBackSettingsPatch)
    compatibleWith(*SyncForRedditCompatible)

    execute {
        requireExtensionMethods(
            "$EXTENSION_CLASS_DESCRIPTOR->$WATCH_METHOD",
            "$EXTENSION_CLASS_DESCRIPTOR->closing(Landroid/app/Activity;II)V",
            "$WINDOWS_CLASS_DESCRIPTOR->$DIALOG_SHOWN",
            "$WINDOWS_CLASS_DESCRIPTOR->$NOTE_CANCELABLE",
            "$WINDOWS_CLASS_DESCRIPTOR->$NOTE_BUILDER",
            "$WINDOWS_CLASS_DESCRIPTOR->builderDialogShown(Ljava/lang/Object;Landroid/app/Dialog;)V",
            "$WINDOWS_CLASS_DESCRIPTOR->$POPUP_SHOWN",
        )
        Fingerprint(
            definingClass = WINDOWS_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)
        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "isPatchIncluded",
        ).method.returnEarly(true)

        // The peek on the screens that only close on back. Before any window exists, so the
        // first screen opened is given one too.
        applicationStartsFingerprint.method.addInstruction(
            0,
            "invoke-static { p0 }, $EXTENSION_CLASS_DESCRIPTOR->$WATCH_METHOD",
        )

        // Keep native MainActivity dispatch (including the startup fix) and legacy image viewers.
        // Only ordinary drag-activity transitions may be replaced.
        mutableClassDefByOrNull("Lcom/laurencedawson/reddit_sync/ui/activities/BaseMaterialDragActivity;")
            ?.methods?.forEach { method ->
                method.implementation?.instructions?.toList()?.forEachIndexed { at, instruction ->
                    val call = instruction as? FiveRegisterInstruction ?: return@forEachIndexed
                    val ref = instruction.getReference<MethodReference>() ?: return@forEachIndexed
                    if (instruction.opcode == Opcode.INVOKE_VIRTUAL &&
                        ref.name == "overridePendingTransition" && ref.parameterTypes == listOf("I", "I") &&
                        ref.returnType == "V") {
                        method.replaceInstruction(at,
                            "invoke-static { v${call.registerC}, v${call.registerD}, v${call.registerE} }, " +
                                "$EXTENSION_CLASS_DESCRIPTOR->closing(Landroid/app/Activity;II)V")
                    }
                }
            }
        val byType = mutableMapOf<String, com.android.tools.smali.dexlib2.iface.ClassDef>()
        classDefForEach { byType[it.type] = it }
        val handlesBack = linkedSetOf<String>()
        val backNames = setOf("onKeyUp", "onKeyDown", "dispatchKeyEvent", "onBackPressed")
        val base = "Lcom/laurencedawson/reddit_sync/ui/activities/BaseActivity;"
        fun ownsBack(type: String): Boolean {
            var at: String? = type
            while (at != null && at != base) {
                val def = byType[at] ?: return false
                if (def.methods.any { method ->
                        method.name in backNames && (method.name == "onBackPressed" ||
                            method.implementation?.instructions?.any {
                                (it as? com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction)
                                    ?.narrowLiteral == 4 && it.opcode in setOf(Opcode.CONST_4, Opcode.CONST_16)
                            } == true)
                    }) return true
                at = def.superclass
            }
            return false
        }

        // Every dialog and popup window the app shows, wherever it is shown from (Sync's own
        // code, androidx's DialogFragment showing a sheet, Material, and this bundle's own), is
        // handed to the extension straight after, which gives its window a back gesture of its
        // own. A dialog is anything whose class leads to the framework's; the call is `show()`,
        // and a popup window's is any of its `show` methods.
        fun leadsTo(type: String, roots: Set<String>): Boolean {
            var at: String? = type
            var steps = 0
            while (at != null && steps++ < 20) {
                if (at in roots) return true
                at = byType[at]?.superclass
            }
            return false
        }
        byType.keys.filter { leadsTo(it, setOf(base)) && ownsBack(it) }
            .forEach { handlesBack += it.removePrefix("L").removeSuffix(";").replace('/', '.') }
        val shows = mutableListOf<Triple<String, String, List<Pair<Int, String>>>>()
        byType.values.filterNot { it.type.startsWith("Lapp/morphe/extension/syncforreddit/ui/gestures/") }
            .forEach { classDef ->
            classDef.methods.forEach { method ->
                val instructions = method.implementation?.instructions?.toList() ?: return@forEach
                val found = mutableListOf<Pair<Int, String>>()
                instructions.forEachIndexed { at, instruction ->
                    if (instruction.opcode != Opcode.INVOKE_VIRTUAL &&
                        instruction.opcode != Opcode.INVOKE_VIRTUAL_RANGE) return@forEachIndexed
                    val called = instruction.getReference<MethodReference>() ?: return@forEachIndexed
                    // Whether back closes a dialog cannot be asked of it (Android 17 refuses the
                    // field), so it is noted as it is said: on the dialog, or on a builder whose
                    // dialog then comes out of show().
                    if (called.name == "setCancelable" && called.parameterTypes == listOf("Z") &&
                        instruction is FiveRegisterInstruction && instruction.registerCount == 2) {
                        val on = instruction.registerC
                        val value = instruction.registerD
                        if (called.returnType == "V" && leadsTo(called.definingClass, FRAMEWORK_DIALOGS)) {
                            found += at to "invoke-static { v$on, v$value }, " +
                                "$WINDOWS_CLASS_DESCRIPTOR->$NOTE_CANCELABLE"
                        } else if (called.definingClass in BUILDERS || leadsTo(called.definingClass, BUILDERS)) {
                            // After the move-result, which nothing may come between; and not
                            // where it writes over the value being noted.
                            val next = instructions.getOrNull(at + 1)
                            val after = if (next?.opcode == Opcode.MOVE_RESULT_OBJECT) at + 1 else at
                            val overwritten = next?.opcode == Opcode.MOVE_RESULT_OBJECT &&
                                (next as OneRegisterInstruction).registerA == value
                            if (!overwritten) {
                                found += after to "invoke-static { v$on, v$value }, " +
                                    "$WINDOWS_CLASS_DESCRIPTOR->$NOTE_BUILDER"
                            }
                        }
                        return@forEachIndexed
                    }
                    if (!called.name.startsWith("show")) return@forEachIndexed
                    val register = when (instruction) {
                        is FiveRegisterInstruction -> instruction.registerC
                        is com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction ->
                            instruction.startRegister
                        else -> return@forEachIndexed
                    }
                    // A builder's show() hands the dialog back rather than being called on it: the
                    // dialog is then the result, read from the move-result that follows.
                    if (called.name == "show" && called.parameterTypes.isEmpty() &&
                        leadsTo(called.returnType, FRAMEWORK_DIALOGS)) {
                        val next = instructions.getOrNull(at + 1)
                        if (next?.opcode == Opcode.MOVE_RESULT_OBJECT) {
                            val result = (next as OneRegisterInstruction).registerA
                            val invoke = if (result > 15) "invoke-static/range { v$result .. v$result }"
                                else "invoke-static { v$result }"
                            found += (at + 1) to "$invoke, $WINDOWS_CLASS_DESCRIPTOR->$DIALOG_SHOWN"
                            // Link builder and result directly; do not leave an ambiguous
                            // global marker that could be consumed by an unrelated dialog.
                            if (register != result && register <= 15 && result <= 15) {
                                found.removeAt(found.lastIndex)
                                found += (at + 1) to "invoke-static { v$register, v$result }, " +
                                    "$WINDOWS_CLASS_DESCRIPTOR->builderDialogShown(Ljava/lang/Object;Landroid/app/Dialog;)V"
                            }
                        }
                        return@forEachIndexed
                    }
                    if (called.returnType != "V") return@forEachIndexed
                    val call = when {
                        called.name == "show" && called.parameterTypes.isEmpty() &&
                            leadsTo(called.definingClass, FRAMEWORK_DIALOGS) -> DIALOG_SHOWN
                        (called.name == "showAsDropDown" || called.name == "showAtLocation") &&
                            leadsTo(called.definingClass, setOf(POPUP_WINDOW)) -> POPUP_SHOWN
                        else -> return@forEachIndexed
                    }
                    val invoke = if (register > 15) "invoke-static/range { v$register .. v$register }"
                        else "invoke-static { v$register }"
                    found += at to "$invoke, $WINDOWS_CLASS_DESCRIPTOR->$call"
                }
                if (found.isNotEmpty()) {
                    shows += Triple(classDef.type, method.name + method.parameterTypes.joinToString("") +
                        method.returnType, found)
                }
            }
        }
        var dialogs = 0
        shows.forEach { (type, signature, found) ->
            val method = mutableClassDefBy(type).methods.first {
                it.name + it.parameterTypes.joinToString("") + it.returnType == signature
            }
            found.sortedByDescending { it.first }.forEach { (at, call) ->
                method.addInstruction(at + 1, call)
                if (call.endsWith(DIALOG_SHOWN) || call.endsWith("builderDialogShown(Ljava/lang/Object;Landroid/app/Dialog;)V")) dialogs++
            }
        }
        if (dialogs == 0) throw PatchException("No dialog is shown anywhere in the app")

        // Handed to the extension: each of these is given the back key it would have had.
        Fingerprint(
            definingClass = EXTENSION_CLASS_DESCRIPTOR,
            name = "handlesBack",
            returnType = "Ljava/lang/String;",
        ).method.addInstructions(
            0,
            """
                const-string v0, "${handlesBack.joinToString(",")}"
                return-object v0
            """,
        )
    }
}
