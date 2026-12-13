package app.morphe.patches.reddit.customclients.sync.syncforreddit.ui

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.util.getReference
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import app.morphe.patcher.util.smali.ExternalLabel
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/** Read the live method each time. Never split bind from its optional result. */
internal fun MutableMethod.afterPostMenuBinding(): Int {
    val code = instructions.toList()
    val bind = code.indexOfFirst {
        (it.opcode == Opcode.INVOKE_STATIC || it.opcode == Opcode.INVOKE_STATIC_RANGE) &&
            it.getReference<MethodReference>()?.definingClass == "Lbutterknife/ButterKnife;"
    }
    if (bind < 0) throw PatchException("Missing post-menu view binding")
    return if (code.getOrNull(bind + 1)?.opcode == Opcode.MOVE_RESULT_OBJECT) bind + 2 else bind + 1
}

/** An unclaimed tap goes to the previous handler, including Sync's own implementation. */
internal fun MutableMethod.handleReportRow(labelGetter: String, handler: String) {
    if (implementation!!.registerCount < 3) throw PatchException("Missing report row scratch register")
    addInstructionsWithLabels(
        0,
        """
            invoke-virtual/range { p1 .. p1 }, $labelGetter()Ljava/lang/String;
            move-result-object v0
            invoke-static { v0 }, $handler
            move-result v0
            if-eqz v0, :sync
            invoke-virtual/range { p0 .. p0 }, Lt9/z1;->x3()V
            return-void
        """,
        ExternalLabel("sync", getInstruction(0)),
    )
}
