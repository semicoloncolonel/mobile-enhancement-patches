package semicoloncolonel.mobilestream.patches.shared.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/**
 * Closes [activity] as soon as it opens, right after the inherited onCreate. For
 * purchase screens: Google Play does not sell to a re-signed app.
 */
internal fun BytecodePatchContext.closeActivityOnOpen(activity: String) {
    val onCreate = mutableClassDefBy(activity).methods.single {
        it.name == "onCreate" && it.parameterTypes.size == 1
    }
    val superCall = onCreate.implementation!!.instructions.indexOfFirst {
        (it.opcode == Opcode.INVOKE_SUPER || it.opcode == Opcode.INVOKE_SUPER_RANGE) &&
            ((it as ReferenceInstruction).reference as MethodReference).name == "onCreate"
    }
    if (superCall < 0) throw PatchException("$activity does not call the inherited onCreate")
    onCreate.addInstructions(
        superCall + 1,
        """
            move-object/from16 v0, p0
            invoke-virtual { v0 }, Landroid/app/Activity;->finish()V
            return-void
        """,
    )
}
