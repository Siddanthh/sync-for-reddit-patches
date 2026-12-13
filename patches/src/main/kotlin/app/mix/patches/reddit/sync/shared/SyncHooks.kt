package app.mix.patches.reddit.sync.shared

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.util.getReference
import app.morphe.util.indexOfFirstInstructionOrThrow
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.returnEarly
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.postBadgesFingerprint
import app.morphe.patches.reddit.customclients.sync.syncforreddit.http.instagram.openExternallyFingerprint
import com.android.tools.smali.dexlib2.Opcode

private const val HOOKS = "Lapp/mix/extension/syncforreddit/shared/SyncHooks;"

/** Numeric options use the same string bridge as existing Sync Up options. */
internal fun configureNumber(owner: String, name: String, raw: String?, fallback: Int, range: IntRange) {
    val value = raw?.trim()?.takeIf { it.isNotEmpty() } ?: fallback.toString()
    val number = value.toIntOrNull()
    require(number != null && number in range) { "$name must be in $range" }
    Fingerprint(definingClass = owner, name = name, parameters = emptyList(),
        returnType = "Ljava/lang/String;").method.returnEarly(number.toString())
}

internal fun enableSyncHook(feature: String) {
    Fingerprint(definingClass = HOOKS, name = "use$feature", parameters = emptyList(), returnType = "Z")
        .method.returnEarly(true)
}

internal val settingsRowsHook = patch {
    dependsOn(sharedExtensionPatch)
    execute {
        Fingerprint(definingClass = "Lpa/d;", name = "t3", parameters = listOf("I"), returnType = "V")
            .method.apply {
                val end = implementation!!.instructions.count() - 1
                check(getInstruction(end).opcode == Opcode.RETURN_VOID) { "Unexpected settings screen exit" }
                addInstructions(end, "invoke-static/range {p0 .. p0}, $HOOKS->settle(Lpa/d;)V")
            }
    }
}

internal val syntheticPostHook = patch {
    dependsOn(sharedExtensionPatch)
    execute {
        postBadgesFingerprint.method.apply {
            for ((getter, hook) in listOf("d" to "archived", "m0" to "locked")) {
                val index = indexOfFirstInstructionOrThrow {
                    opcode == Opcode.INVOKE_VIRTUAL &&
                        getReference<MethodReference>()?.toString() == "Lxa/d;->$getter()Z"
                }
                val post = getInstruction<FiveRegisterInstruction>(index).registerC
                replaceInstruction(index, "invoke-static { v$post }, $HOOKS->$hook(Lxa/d;)Z")
            }
        }
        openExternallyFingerprint.method.addInstructions(
            0,
            """
                invoke-static/range { p1 .. p1 }, $HOOKS->external(Ljava/lang/String;)Ljava/lang/String;
                move-result-object p1
            """.trimIndent()
        )
    }
}
