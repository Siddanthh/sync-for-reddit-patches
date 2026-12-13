package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui.polls

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.getReference
import app.morphe.patches.reddit.customclients.sync.syncforreddit.extension.sharedExtensionPatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference

private const val ROUTER = "Lapp/mix/extension/syncforreddit/shared/SyncHooks;"

// Both transforms own the same column. Resolve all exact writes before inserting anything.
internal val postBodyHook = bytecodePatch {
    dependsOn(sharedExtensionPatch)
    execute {
        postParserFingerprint.method.apply {
            val code = instructions.toList()
            val sites = code.mapIndexedNotNull { index, key ->
                if (key.opcode != Opcode.CONST_STRING && key.opcode != Opcode.CONST_STRING_JUMBO)
                    return@mapIndexedNotNull null
                if (key.getReference<StringReference>()?.string != "selftext_processed")
                    return@mapIndexedNotNull null
                val call = code.getOrNull(index + 1) as? FiveRegisterInstruction
                    ?: return@mapIndexedNotNull null
                if (call.opcode != Opcode.INVOKE_VIRTUAL ||
                    call.getReference<MethodReference>()?.toString() !=
                    "Landroid/content/ContentValues;->put(Ljava/lang/String;Ljava/lang/String;)V" ||
                    call.registerD != (key as OneRegisterInstruction).registerA)
                    return@mapIndexedNotNull null
                Triple(index, call.registerC, call.registerE)
            }
            if (sites.isEmpty()) throw PatchException("No processed post body writes found")
            sites.asReversed().forEach { (index, values, body) ->
                addInstructions(index, """
                    invoke-static { v$values, v$body }, $ROUTER->postBody(Landroid/content/ContentValues;Ljava/lang/String;)Ljava/lang/String;
                    move-result-object v$body
                """.trimIndent())
            }
        }
    }
}
