/*
 * Adapted from TheLastWallaby/revanced-redditsync, src/patches/SyncCompatPatches.kt.
 * https://github.com/TheLastWallaby/revanced-redditsync
 * Distributed under GPL-3.0; see notices/revanced-redditsync-main.
 */
package app.unified.compat
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.removeInstructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderInstruction
import com.android.tools.smali.dexlib2.builder.BuilderOffsetInstruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.proxy.mutableTypes.MutableClass
import app.morphe.patcher.util.proxy.mutableTypes.MutableField
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.MethodParameter
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableField
import app.morphe.patcher.patch.*
import app.morphe.patches.reddit.customclients.sync.SyncForRedditFreeCompatible
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch


internal fun MutableMethod.resetBody(registers: Int, code: String) {
    val owner = mutableClassDefBy(definingClass)
    val replacement = MutableMethod(ImmutableMethod(
        definingClass, name, parameters, returnType, accessFlags,
        annotations, hiddenApiRestrictions, MutableMethodImplementation(registers)
    ))
    replacement.addInstructions(0, code)
    check(owner.methods.remove(this)) { "Could not replace body of $this" }
    owner.methods.add(replacement)
}

internal fun MutableClass.addOverride(name: String, returns: String, registers: Int, code: String) {
    if (methods.any { it.name == name && it.parameterTypes.isEmpty() })
        throw PatchException("$type already overrides $name")
    val method = MutableMethod(ImmutableMethod(type, name, emptyList<MethodParameter>(), returns,
        AccessFlags.PUBLIC.value, emptySet(), emptySet(), MutableMethodImplementation(registers)))
    method.addInstructions(0, code)
    methods.add(method)
}
internal fun Instruction.stringValue(): String? =
    ((this as? ReferenceInstruction)?.reference as? StringReference)?.string

internal fun Instruction.methodRef(): MethodReference? =
    (this as? ReferenceInstruction)?.reference as? MethodReference

internal fun Instruction.registerA(): Int? = (this as? OneRegisterInstruction)?.registerA

internal fun Instruction.branchTarget(): Instruction =
    (this as BuilderOffsetInstruction).target.location.instruction
        ?: throw PatchException("Unsupported comment media branch layout.")

internal fun List<BuilderInstruction>.singleIndex(what: String, predicate: (Int) -> Boolean): Int {
    val matches = indices.filter(predicate)
    if (matches.size != 1) throw PatchException("Expected one $what in Sync 23033, found ${matches.size}.")
    return matches.single()
}

internal fun layout(valid: Boolean, what: String) {
    if (!valid) throw PatchException("Unsupported $what layout. This patch targets Sync build 23033 only.")
}
