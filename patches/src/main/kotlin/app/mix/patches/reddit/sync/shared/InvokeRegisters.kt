package app.mix.patches.reddit.sync.shared

import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction

/** Only for instance calls. The receiver is the first argument in either encoding. */
internal fun Instruction.instanceReceiver(): Int = when (opcode) {
    Opcode.INVOKE_DIRECT, Opcode.INVOKE_VIRTUAL -> (this as FiveRegisterInstruction).registerC
    Opcode.INVOKE_DIRECT_RANGE, Opcode.INVOKE_VIRTUAL_RANGE -> (this as RegisterRangeInstruction).startRegister
    else -> error("Expected a constructor or virtual call, found $opcode")
}
