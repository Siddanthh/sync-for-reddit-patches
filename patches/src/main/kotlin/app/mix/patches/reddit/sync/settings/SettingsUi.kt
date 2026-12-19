/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.patches.reddit.sync.settings

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction

import app.morphe.patcher.patch.classDefBy
import app.morphe.patcher.patch.mutableClassDefBy
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import app.morphe.patcher.util.getReference
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import app.mix.patches.reddit.sync.shared.instanceReceiver

import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

internal fun installSettingsUi() {
    val root = classDefBy { it.sourceFile == "PreferencesNewRootFragment.java" }
    val base = classDefBy(root.superclass!!)
    val create =
        root.methods.single { it.parameterTypes == listOf("Landroid/os/Bundle;", "Ljava/lang/String;") }
    val load = create.references()
        .first { it.definingClass == base.type && it.parameterTypes == listOf("I") && it.returnType == "V" }
    val contextGetter = base.methods.flatMap {
        it.implementation?.instructions?.mapNotNull { instruction -> instruction.getReference<MethodReference>() }
            ?.toList().orEmpty()
    }
        .first { it.definingClass == FRAGMENT && it.parameterTypes.isEmpty() && it.returnType == "Landroid/content/Context;" }
    val find = create.references()
        .first { it.parameterTypes == listOf("Ljava/lang/CharSequence;") && it.returnType == PREFERENCE }
    val preference = classDefBy(PREFERENCE)
    val preferenceKey = base.methods.first {
        it.parameterTypes == listOf(PREFERENCE) && it.returnType == "V" && it.references()
            .any { ref -> ref.returnType == "Ljava/lang/String;" }
    }
        .references().first { it.definingClass == PREFERENCE && it.returnType == "Ljava/lang/String;" }
    val summarySetter = base.methods.flatMap {
        it.implementation?.instructions?.mapNotNull { instruction -> instruction.getReference<MethodReference>() }
            ?.toList().orEmpty()
    }
        .first { it.definingClass == PREFERENCE && it.parameterTypes == listOf("Ljava/lang/CharSequence;") && it.returnType == "V" }
    val listenerInterface = classDefBy { candidate ->
        candidate.type.startsWith("Landroidx/preference/Preference\$") && candidate.methods.any {
            it.parameterTypes == listOf(PREFERENCE) && it.returnType == "Z"
        }
    }
    val listenerCallback =
        listenerInterface.methods.single { it.parameterTypes == listOf(PREFERENCE) && it.returnType == "Z" }
    val listenerSetter = preference.methods.single { it.parameterTypes == listOf(listenerInterface.type) }
    // Each screen's PreferenceClickListener passes the tapped row's key to the screen's clickKey.
    fun clickListener(owner: String) = mutableClassDefBy(owner.replace(";", "\$PreferenceClickListener;")).apply {
        interfaces.add(listenerInterface.type)
        define(
            listenerCallback.name, listOf(PREFERENCE), "Z", """
                invoke-virtual {p1}, $preferenceKey
                move-result-object v0
                invoke-static {v0}, $owner->clickKey(Ljava/lang/String;)Z
                move-result v0
                return v0
            """.trimIndent()
        )
    }
    val webUi = "Lapp/mix/extension/syncforreddit/web/WebSessionSettingsUi;"
    val webListener = clickListener(webUi)
    val diagnosticsListener = clickListener(DIAGNOSTICS_UI)
    val fontsListener = clickListener(FONTS_UI)

    // Fragment.onResume is renamed in Sync, so it is the call its resume step makes before checking
    // the super call was made.
    val onResume = classDefBy(FRAGMENT).methods.single {
        it.strings().contains(" did not call through to super.onResume()")
    }.references().first { it.definingClass == FRAGMENT && it.parameterTypes.isEmpty() && it.returnType == "V" }.name

    val resetKeys = base.methods.single {
        it.parameterTypes.isEmpty() && it.returnType == "Ljava/util/ArrayList;" &&
            it.references().any { ref -> ref.definingClass == "Landroidx/preference/PreferenceGroup;" && ref.returnType == "I" }
    }
    listOf(
        Triple(MORPHE_SETTINGS, "MorpheFragment", -101),
        Triple(MORPHE_SETTINGS, "RestoreFragment", -103),
        Triple(webUi, "WebFragment", -104),
        Triple(MORPHE_SETTINGS, "CustomFeedFragment", -105),
        Triple(DIAGNOSTICS_UI, "DiagnosticsFragment", -106),
        Triple(MORPHE_SETTINGS, "FontsFragment", -108),
        Triple(MORPHE_SETTINGS, "AppearanceFragment", -109),
    ).forEach { (owner, name, mode) ->
        val fragment = mutableClassDefBy(owner.replace(";", "\$$name;"))
        fragment.setSuperClass(base.type)
        fragment.constructor(base.type)
        fragment.define(resetKeys.name, emptyList(), "Ljava/util/ArrayList;", """
            const/16 v0, $mode
            invoke-static {v0}, $MORPHE_SETTINGS->resetKeys(I)Ljava/util/ArrayList;
            move-result-object v0
            return-object v0
        """.trimIndent())
        fragment.define(
            create.name, create.parameterTypes.map { it.toString() }, "V", """
                invoke-virtual {p0}, $contextGetter
                move-result-object v0
                const/16 v1, $mode
                invoke-static {v0, v1}, $MORPHE_SETTINGS->screenResource(Landroid/content/Context;I)I
                move-result v0
                invoke-virtual {p0, v0}, $load
                invoke-super {p0, p1, p2}, ${base.type}->${create.name}(Landroid/os/Bundle;Ljava/lang/String;)V
                ${if (mode == -104) "invoke-static {p0}, $webUi->refreshNative(Ljava/lang/Object;)V" else ""}
                ${if (mode == -106) "invoke-static {p0}, $DIAGNOSTICS_UI->refreshNative(Ljava/lang/Object;)V" else ""}
                ${if (mode == -108) "invoke-static {p0}, $FONTS_UI->refreshNative(Ljava/lang/Object;)V" else ""}
                return-void
            """.trimIndent()
        )
        if (mode == -104) fragment.define(onResume, emptyList(), "V", """
            invoke-super {p0}, ${base.type}->$onResume()V
            invoke-static {p0}, $webUi->refreshNative(Ljava/lang/Object;)V
            return-void
        """.trimIndent())
        // Back from picking a font, its name is asked.
        if (mode == -108) fragment.define(onResume, emptyList(), "V", """
            invoke-super {p0}, ${base.type}->$onResume()V
            invoke-static {p0}, $FONTS_UI->resumed(Ljava/lang/Object;)V
            return-void
        """.trimIndent())
    }

    val twoState = classDefBy("Landroidx/preference/TwoStatePreference;")
    // setChecked: the (Z)V method that persists the new state through Preference.
    val setChecked = twoState.methods.single {
        it.parameterTypes == listOf("Z") && it.returnType == "V" && it.references().any { ref ->
            ref.definingClass == PREFERENCE && ref.parameterTypes == listOf("Z") && ref.returnType == "Z"
        }
    }
    mutableClassDefBy(webUi).define("refreshNative", listOf("Ljava/lang/Object;"), "V", """
        check-cast p0, ${base.type}
        const-string v0, "morphe_web_status"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-static {}, $webUi->status()Ljava/lang/String;
        move-result-object v2
        invoke-virtual {v1, v2}, $summarySetter
        new-instance v3, ${webListener.type}
        invoke-direct {v3}, ${webListener.type}-><init>()V
        const-string v0, "morphe_web_sign_in"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        const-string v0, "morphe_web_clear"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        const-string v0, "morphe_web_auto"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        invoke-static {p0}, $webUi->remember(Ljava/lang/Object;)V
        invoke-static {}, $webUi->autoStatus()Ljava/lang/String;
        move-result-object v2
        invoke-virtual {v1, v2}, $summarySetter
        check-cast v1, ${twoState.type}
        invoke-static {}, $webUi->autoEnabled()Z
        move-result v2
        invoke-virtual {v1, v2}, ${twoState.type}->${setChecked.name}(Z)V
        const-string v0, "morphe_web_credentials"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        invoke-static {}, $webUi->credentialsStatus()Ljava/lang/String;
        move-result-object v2
        invoke-virtual {v1, v2}, $summarySetter
        const-string v0, "morphe_web_forget"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        const-string v0, "morphe_web_test"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        return-void
    """.trimIndent(), AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)

    mutableClassDefBy(DIAGNOSTICS_UI).define("refreshNative", listOf("Ljava/lang/Object;"), "V", """
        check-cast p0, ${base.type}
        invoke-static {p0}, $DIAGNOSTICS_UI->remember(Ljava/lang/Object;)V
        new-instance v3, ${diagnosticsListener.type}
        invoke-direct {v3}, ${diagnosticsListener.type}-><init>()V
        const-string v0, "morphe_diagnostics_capture"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        const-string v0, "morphe_diagnostics_share"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        invoke-static {}, $DIAGNOSTICS_UI->reportStatus()Ljava/lang/String;
        move-result-object v2
        invoke-virtual {v1, v2}, $summarySetter
        const-string v0, "morphe_diagnostics_clear"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        const-string v0, "morphe_diagnostics_export"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        const-string v0, "morphe_diagnostics_trace"
        invoke-virtual {p0, v0}, $find
        move-result-object v1
        invoke-virtual {v1, v3}, $listenerSetter
        return-void
    """.trimIndent(), AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)

    mutableClassDefBy(FONTS_UI).define("refreshNative", listOf("Ljava/lang/Object;"), "V", buildString {
        appendLine("check-cast p0, ${base.type}")
        appendLine("invoke-static {p0}, $FONTS_UI->remember(Ljava/lang/Object;)V")
        appendLine("new-instance v3, ${fontsListener.type}")
        appendLine("invoke-direct {v3}, ${fontsListener.type}-><init>()V")
        listOf("morphe_fonts_add", "morphe_fonts_manage").forEach { key ->
            appendLine("const-string v0, \"$key\"")
            appendLine("invoke-virtual {p0, v0}, $find")
            appendLine("move-result-object v1")
            appendLine("invoke-virtual {v1, v3}, $listenerSetter")
            appendLine("invoke-static {v0}, $FONTS_UI->status(Ljava/lang/String;)Ljava/lang/String;")
            appendLine("move-result-object v2")
            appendLine("invoke-virtual {v1, v2}, $summarySetter")
        }
        appendLine("return-void")
    }, AccessFlags.PUBLIC.value or AccessFlags.STATIC.value)

    installFontDialog()
    installDialogBridge(base.type)
    installWrapper()
}

private fun installFontDialog() {
    val input = classDefBy(INPUT)
    val inputCreate =
        input.methods.single { it.parameterTypes == listOf("Landroid/view/View;", "Landroid/os/Bundle;") }
    val prefill = input.methods.single {
        it.parameterTypes == listOf("Ljava/lang/String;") && it.references()
            .any { ref -> ref.name == "setText" }
    }
    val submitted = input.methods.single {
        it.parameterTypes == listOf("Ljava/lang/String;") && it.strings().contains("TODO")
    }
    val dismiss = input.methods.flatMap {
        it.implementation?.instructions?.mapNotNull { instruction -> instruction.getReference<MethodReference>() }
            ?.toList().orEmpty()
    }
        .first { it.definingClass == "Lcom/google/android/material/bottomsheet/BottomSheetDialogFragment;" && it.parameterTypes.isEmpty() && it.returnType == "V" }
    val inputInterface = classDefBy(input.interfaces.single())
    val interfaceCalls = inputCreate.references().filter { it.definingClass == inputInterface.type }
    val buttonName = interfaceCalls.last().name
    val hintName = interfaceCalls.single { it.name != "getTitle" && it.name != buttonName }.name
    // A font's name, asked in the same sheet.
    val label = mutableClassDefBy(FONTS_UI.replace(";", "\$LabelDialog;"))
    label.setSuperClass(INPUT)
    label.constructor(INPUT)
    listOf("getTitle" to "labelTitle", hintName to "labelTitle", buttonName to "labelButton").forEach { (name, source) ->
        label.define(name, emptyList(), "Ljava/lang/String;", """
            invoke-static {}, $FONTS_UI->$source()Ljava/lang/String;
            move-result-object v0
            return-object v0
        """.trimIndent())
    }
    label.define(inputCreate.name, inputCreate.parameterTypes.map { it.toString() }, "V", """
        invoke-super {p0, p1, p2}, $inputCreate
        invoke-static {}, $FONTS_UI->labelDraft()Ljava/lang/String;
        move-result-object v0
        invoke-virtual {p0, v0}, $prefill
        return-void
    """.trimIndent())
    label.define(submitted.name, listOf("Ljava/lang/String;"), "V", """
        invoke-static {p1}, $FONTS_UI->labelSubmitted(Ljava/lang/String;)V
        invoke-virtual {p0}, $dismiss
        return-void
    """.trimIndent())
    label.define("onDismiss", listOf("Landroid/content/DialogInterface;"), "V", """
        invoke-super {p0, p1}, $INPUT->onDismiss(Landroid/content/DialogInterface;)V
        invoke-static {}, $FONTS_UI->labelCancelled()V
        return-void
    """.trimIndent())
}

/** [baseType] is the native preference fragment superclass resolved from Sync's root screen. */
private fun installDialogBridge(baseType: String) {
    val base = classDefBy(baseType)
    val bridge = mutableClassDefBy(SETTINGS_UI_BRIDGE)
    val showDialog = base.methods.single {
        it.parameterTypes == listOf(PREFERENCE) && it.references()
            .any { ref -> ref.returnType == "Landroidx/fragment/app/FragmentManager;" }
    }
    val manager = showDialog.references().single { it.returnType == "Landroidx/fragment/app/FragmentManager;" }
    val show = showDialog.references()
        .single { it.parameterTypes == listOf("Landroidx/fragment/app/FragmentManager;", "Ljava/lang/String;") }
    bridge.define(
        "showNative", listOf("Ljava/lang/Object;", "Ljava/lang/Object;"), "V", """
            check-cast p0, $FRAGMENT
            check-cast p1, ${show.definingClass}
            invoke-virtual {p0}, $manager
            move-result-object v0
            const-string v1, "morphe.settings.dialog"
            invoke-virtual {p1, v0, v1}, $show
            return-void
        """.trimIndent(), AccessFlags.PUBLIC.value or AccessFlags.STATIC.value
    )
}

/** Routes only Morphe screen IDs through the native preference wrapper. */
private fun installWrapper() {
    val wrapper = mutableClassDefBy { candidate ->
        candidate.sourceFile == "PreferenceWrapperFragment.java" && candidate.methods.any {
            it.parameterTypes == listOf("I") && it.returnType == FRAGMENT
        }
    }
    val factory = wrapper.methods.single { it.parameterTypes == listOf("I") && it.returnType == FRAGMENT }
    factory.addInstructions(0, "nop")
    factory.addInstructions(
        0, """
            invoke-static/range {p1 .. p1}, $MORPHE_SETTINGS->createNative(I)Ljava/lang/Object;
            move-result-object t0
            if-eqz t0, :morphe_factory_original
            check-cast t0, $FRAGMENT
            return-object t0
        """.trimIndent(), ExternalLabel("morphe_factory_original", factory.getInstruction(0))
    )
    val title = wrapper.methods.single {
        it.parameterTypes.isEmpty() && it.returnType == "Ljava/lang/String;" && it.strings()
            .contains("Unsupported preference fragment.")
    }
    val modeField = title.implementation!!.instructions.mapNotNull { it.getReference<FieldReference>() }
        .first { it.type == "I" }
    title.addInstructions(0, "nop")
    title.addInstructions(
        0, """
            iget t0, p0, $modeField
            invoke-static {t0}, $MORPHE_SETTINGS->screenTitle(I)Ljava/lang/String;
            move-result-object t0
            if-eqz t0, :morphe_title_original
            return-object t0
        """.trimIndent(), ExternalLabel("morphe_title_original", title.getInstruction(0))
    )
}

internal fun installPreferenceMigration() {
    val restore = mutableClassDefBy { candidate ->
        candidate.sourceFile == "PreferencesBackupFragment.java" && candidate.superclass == "Ljava/lang/Thread;" &&
            candidate.methods.any { method -> method.name == "run" && method.references().any {
                ref -> ref.definingClass == "Lorg/json/JSONObject;" && ref.name == "keys"
            } }
    }.methods.single { it.name == "run" }
    val instructions = restore.implementation!!.instructions.toList()
    val parsed = instructions.indexOfFirst {
        it.getReference<MethodReference>()?.let { ref ->
            ref.definingClass == "Lorg/json/JSONObject;" && ref.name == "<init>" &&
                ref.parameterTypes == listOf("Ljava/lang/String;")
        } == true
    }
    check(parsed >= 0) { "Missing backup JSON constructor" }
    val receiver = instructions[parsed].instanceReceiver()
    restore.addInstructions(parsed + 1,
        "invoke-static/range {v$receiver .. v$receiver}, $MORPHE_SETTINGS->prepareRestore(Lorg/json/JSONObject;)V")
}

/** Sync splits the deep link on dashes, so the negative modes of Morphe screens never parse. */
internal fun installSettingsDeepLinkFix() {
    fixSettingsLinkSplit(SettingsDeepLinkFingerprint.method)
    fixSettingsLinkSplit(SettingsShortcutClickFingerprint.method)
}

private fun fixSettingsLinkSplit(method: MutableMethod) {
    val instructions = method.implementation!!.instructions
    val error = instructions.indexOfFirst {
        it.getReference<StringReference>()?.string == "Error loading linked setting"
    }
    val scheme = instructions.indexOfFirst {
        it.getReference<StringReference>()?.string == "sync-settings://"
    }
    check(scheme in 0 until error) { "Missing deep-link parse block" }
    val splits = instructions.withIndex().filter { (index, instruction) ->
        index in (scheme + 1) until error && instruction.opcode == Opcode.INVOKE_VIRTUAL &&
                instruction.getReference<MethodReference>()?.let {
                    it.definingClass == "Ljava/lang/String;" && it.name == "split" } == true
    }
    check(splits.size == 2) { "Unexpected deep-link split count" }
    for ((index, instruction) in splits) {
        val receiver = (instruction as FiveRegisterInstruction).registerC
        method.replaceInstruction(index,
            "invoke-static {v$receiver}, $SETTINGS_UI_BRIDGE->linkParts(Ljava/lang/String;)[Ljava/lang/String;")
    }
}
