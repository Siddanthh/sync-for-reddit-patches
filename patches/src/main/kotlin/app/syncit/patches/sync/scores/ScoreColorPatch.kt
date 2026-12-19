package app.syncit.patches.sync.scores

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.patch
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.syncit.patches.sync.Constants.SYNC_FOR_REDDIT
import app.syncit.patches.sync.extension.sharedExtensionPatch
import app.syncit.patches.sync.extension.runtimeSettingsPatch
import app.syncit.patches.sync.extension.appearanceSwitch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

private const val EXTENSION_CLASS_DESCRIPTOR =
    "Lapp/syncit/extension/ScoreColorPatch;"

@Suppress("unused")
val scoreColorPatch = patch(
    name = "Color post scores",
    default = true,
    description = "Colors a post's score number orange when positive and purple when negative. " +
            "The more points a post has, the stronger the color. The word points keeps the normal text color."
) {
    dependsOn(app.unified.credits.attributionPatch)
    compatibleWith(SYNC_FOR_REDDIT)

    dependsOn(sharedExtensionPatch, runtimeSettingsPatch)

    execute {
        appearanceSwitch("morphe_appearance_post_scores", "Color post scores", "Tint positive and negative post scores.")
        colorScoreWrites(postStatsFingerprint.method)
        colorScoreWrites(postHeaderFingerprint.method)
    }
}

private fun colorScoreWrites(method: MutableMethod) {
    val instructions = method.implementation!!.instructions.toList()

    val scoreWrites = instructions.withIndex().filter { (_, instruction) ->
        val reference = instruction.getReference<MethodReference>()
        reference?.definingClass == "Lt7/e0;" &&
                (reference.name == "a" || reference.name == "c") &&
                reference.parameterTypes == listOf("I") &&
                reference.returnType == "Ljava/lang/String;"
    }.map { it.index }

    check(scoreWrites.isNotEmpty()) { "Could not find where the score text is formatted." }

    // Multiple number formatters can converge on the same append.
    val sites = scoreWrites.map { scoreSite(instructions, it) }.groupBy { it.append }
    val unique = sites.values.map { candidates ->
        candidates.distinct().singleOrNull()
            ?: error("Ambiguous score registers at append ${candidates.first().append}")
    }
    for (site in unique.sortedByDescending { it.append }) {
        method.colorScore(site, "p2")
    }
}

internal data class ScoreSite(val append: Int, val builder: Int, val start: Int)

internal fun scoreSite(instructions: List<Instruction>, anchor: Int): ScoreSite {
    // Only match the void overload so the injection cannot split an invoke/result pair.
    val append = (anchor + 1 until instructions.size).firstOrNull { index ->
        val ref = instructions[index].getReference<MethodReference>()
        ref?.definingClass == "Loc/c;" && ref.name == "b" &&
            ref.parameterTypes == listOf("Ljava/lang/CharSequence;") && ref.returnType == "V"
    } ?: error("Could not find the score append.")

    val builder = when (val call = instructions[append]) {
        is FiveRegisterInstruction -> call.registerC
        is RegisterRangeInstruction -> call.startRegister
        else -> error("Unsupported score append instruction.")
    }
    val startCall = (anchor - 1 downTo 0).firstOrNull { index ->
        val ref = instructions[index].getReference<MethodReference>()
        ref?.definingClass == "Loc/c;" && ref.name == "n" &&
            ref.parameterTypes.isEmpty() && ref.returnType == "I"
    } ?: error("Could not find the score start.")
    val result = instructions[startCall + 1]
    check(result.opcode == Opcode.MOVE_RESULT) { "Missing score start result." }
    return ScoreSite(append, builder, (result as OneRegisterInstruction).registerA)
}

internal fun MutableMethod.colorScore(site: ScoreSite, model: String, comment: Boolean = false) {
    val hook = if (comment) "applyComment" else "apply"
    // Stage consecutive arguments so high builder and position registers are also valid.
    addInstructions(
        site.append + 1,
        """
            invoke-virtual/range { $model .. $model }, Lxa/d;->L0()I
            move-result t2
            move-object/from16 t0, v${site.builder}
            move/from16 t1, v${site.start}
            invoke-static { t0, t1, t2 }, $EXTENSION_CLASS_DESCRIPTOR->$hook(Loc/c;II)V
        """.trimIndent()
    )
}
