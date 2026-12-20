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


private const val REDGIFS_LINKS = "Lapp/morphe/extension/syncforreddit/compat/RedgifsLinkCompat;"
private const val LINK_HANDLER = "Ly7/a;"

val fixSyncRedgifsLinkIds = bytecodePatch(
    name = "Fix RedGifs link IDs",
    description = "Read the RedGifs video ID from links with a slash before their query or fragment, such as " +
        "redgifs.com/watch/<id>/?92, which Sync read as an empty ID (\"Error connecting to Redgifs\").",
) {
    compatibleWith(SyncForRedditFreeCompatible)
    dependsOn(app.unified.credits.attributionPatch, sharedExtensionPatch)
    execute {
        // LinkHandler.d (getGfycatId) gives the RedGifs ID for full screen, peek, downloads and autoplay.
        val handler = mutableClassDefBy(classDefByOrNull { it.type == LINK_HANDLER && it.sourceFile == "LinkHandler.java" }
            ?: throw PatchException("Expected Sync LinkHandler was not found. This patch targets build 23033 only."))
        val id = handler.methods.singleOrNull {
            it.name == "d" && it.parameterTypes == listOf("Ljava/lang/String;") && it.returnType == "Ljava/lang/String;" &&
                AccessFlags.STATIC.isSet(it.accessFlags)
        } ?: throw PatchException("Unsupported Sync RedGifs ID reader.")
        val code = id.implementation!!.instructions
        if (code.any { it.methodRef()?.definingClass == REDGIFS_LINKS }) throw PatchException("RedGifs link ID fix is already installed.")
        // p0 is the link: Sync takes the text after its last "/", then cuts at "?" and "#".
        layout(id.implementation!!.registerCount == 9 &&
            listOf("/", "?", "#", ".webm", "-size_restricted", "-max-1mb-poster", "Crashing getGfycatId() URL: ")
                .all { s -> code.any { it.stringValue() == s } } &&
            code.any { it.methodRef()?.let { m -> m.definingClass == "Ljava/lang/String;" && m.name == "lastIndexOf" } == true },
            "Sync RedGifs ID reader")
        id.addInstructions(0, """
            invoke-static {p0}, $REDGIFS_LINKS->normalize(Ljava/lang/String;)Ljava/lang/String;
            move-result-object p0
        """.trimIndent())
    }
}
