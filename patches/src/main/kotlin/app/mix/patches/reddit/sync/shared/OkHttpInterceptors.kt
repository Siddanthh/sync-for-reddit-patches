/*
 * Copyright 2026 IMXEren.
 * https://gitlab.com/IMXEren/mix-patches
 *
 * See the included NOTICE file for GPLv3 §7(b) and §7(c) terms that apply to this code.
 */
package app.mix.patches.reddit.sync.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch

private const val CLIENT_HOOKS = "Lapp/mix/extension/syncforreddit/shared/ClientHooks;"

internal val apiClientHook = patch {
    dependsOn(sharedExtensionPatch)
    execute { installClientHooks("api", CreateOkHttpClientFingerprint.method) }
}

internal val imageClientHook = patch {
    dependsOn(sharedExtensionPatch)
    execute { installClientHooks("images", GlideClientFingerprint.method) }
}

// One shared insertion per builder. User-facing patches change only their own inclusion flag.
internal fun installOkHttpInterceptor(extensionClass: String) {
    val feature = extensionClass.substringAfterLast('/').removeSuffix(";")
    Fingerprint(definingClass = CLIENT_HOOKS, name = "use$feature", parameters = emptyList(), returnType = "Z")
        .method.returnEarly(true)
}

private fun installClientHooks(entry: String, clientMethod: MutableMethod) = clientMethod.apply {
    val index = indexOfFirstInstructionOrThrow {
        getReference<MethodReference>()?.toString() == "Lokhttp3/OkHttpClient\$Builder;-><init>()V"
    }
    val register = getInstruction<Instruction>(index).instanceReceiver()
    addInstructions(
        index + 1,
        "invoke-static/range {v$register .. v$register}, $CLIENT_HOOKS->$entry(Lokhttp3/OkHttpClient\$Builder;)V",
    )
}

/** Captures Sync's client after the builder has applied the app's network settings. */
internal fun captureOkHttpClient(extensionClass: String) = CreateOkHttpClientFingerprint.method.apply {
    val store = indexOfFirstInstructionOrThrow {
        opcode == Opcode.SPUT_OBJECT && getReference<FieldReference>()?.type == "Lokhttp3/OkHttpClient;"
    }
    val client = getInstruction<OneRegisterInstruction>(store).registerA
    addInstructions(store,
        "invoke-static/range {v$client .. v$client}, $extensionClass->setClient(Lokhttp3/OkHttpClient;)V")
}
