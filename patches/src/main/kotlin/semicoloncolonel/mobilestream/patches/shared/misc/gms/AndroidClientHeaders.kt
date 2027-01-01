package semicoloncolonel.mobilestream.patches.shared.misc.gms

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.string
import app.morphe.patcher.util.matchAllMethodIndicesForEach
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.RegisterRangeInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

/**
 * The declared type of the parameter that the call's [register]th argument
 * register carries, or null for the receiver, the second half of a long or
 * double, or a register past the end. A non-static call passes the receiver
 * first, and a long or double takes two registers.
 */
private fun MethodReference.parameterTypeAt(register: Int, isStatic: Boolean): String? {
    var slot = if (isStatic) 0 else 1
    if (register < slot) return null
    for (type in parameterTypes) {
        val name = type.toString()
        if (slot == register) return name
        slot += if (name == "J" || name == "D") 2 else 1
        if (slot > register) return null
    }
    return null
}

/**
 * Google API keys restricted to Android apps check the package and
 * the signing certificate that the app sends in X-Android-Package
 * and X-Android-Cert. GmsCore does this for calls that go through
 * it, but Firebase Auth, Firebase Installations, and Places call
 * Google's servers themselves, with the re-signed certificate, and
 * are refused ("Requests from this Android client application are
 * blocked"). NewsBreak 26.46.1 signs in with Google through
 * Firebase Auth. The headers now carry the original values.
 *
 * GmsCore support calls this. An app that keeps Google Play services needs it
 * for its push alerts, which start with a call to Firebase Installations.
 *
 * @param signature SHA-1 of the original app signing certificate.
 */
internal fun BytecodePatchContext.restoreAndroidClientHeaders(packageName: String, signature: String) {
    mapOf(
        "X-Android-Cert" to signature.uppercase(),
        "X-Android-Package" to packageName,
    ).forEach { (header, value) ->
        string(header).matchAllMethodIndicesForEach(requireMatches = false) { index ->
            val key = getInstruction<OneRegisterInstruction>(index).registerA
            for (call in index + 1 until instructions.size) {
                val insn = instructions[call]
                val registers = when (insn) {
                    is FiveRegisterInstruction -> listOf(
                        insn.registerC, insn.registerD, insn.registerE, insn.registerF, insn.registerG,
                    ).take(insn.registerCount)
                    is RegisterRangeInstruction -> (0 until insn.registerCount).map { insn.startRegister + it }
                    else -> continue
                }
                // dexlib2 names opcodes in smali form, such as "invoke-virtual".
                if (!insn.opcode.name.startsWith("invoke")) continue
                val position = registers.indexOf(key)
                if (position < 0 || position + 1 >= registers.size) continue
                // Only a call that takes the header's value as the next
                // String argument, such as setRequestProperty(name, value)
                // or header(name, value), gets the original value. gRPC's
                // Metadata.Key.of(name, marshaller) takes a marshaller there,
                // and a String in its place crashes Firebase In-App Messaging.
                val target = registers[position + 1]
                val isStatic = insn.opcode.name.startsWith("invoke-static")
                val reference = (insn as ReferenceInstruction).reference as? MethodReference
                // const-string reaches registers v0 to v255.
                if (target < 256 && reference != null &&
                    reference.parameterTypeAt(position + 1, isStatic) == "Ljava/lang/String;"
                ) {
                    addInstruction(call, "const-string v$target, \"$value\"")
                }
                break
            }
        }
    }
}
