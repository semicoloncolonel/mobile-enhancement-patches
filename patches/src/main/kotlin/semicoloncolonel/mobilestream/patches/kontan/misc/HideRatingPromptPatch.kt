package semicoloncolonel.mobilestream.patches.kontan.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import semicoloncolonel.mobilestream.patches.kontan.shared.Constants
import semicoloncolonel.mobilestream.patches.kontan.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.misc.forEachMatchingMethod
import semicoloncolonel.mobilestream.patches.shared.misc.hasSignature

// Kontan 1.5.3 decides in its Dart code when to ask for a rating. The Remote
// Config value enable_in_app_review turns that on. The Remote Config plugin
// converts every value for the Dart code in one method, which now receives the
// value as false (KontanPrompts.hideRating).
//
// As a second layer, the in_app_review plugin answers the app's
// "requestReview" call with success(null) at once, as it does after Play
// decides not to show the sheet. R8 renamed and inlined Google Play's review
// classes, so the shared Hide rating prompt has no launchReviewFlow call to
// match here.

private const val HIDE_RATING =
    "Lsemicoloncolonel/mobilestream/extension/kontan/KontanPrompts;->hideRating(Ljava/util/Map;)Ljava/util/Map;"
private const val CONFIG_VALUE = "Lcom/google/firebase/remoteconfig/FirebaseRemoteConfigValue;"
private const val REQUEST_REVIEW = "requestReview: called"

private fun Instruction.string() =
    ((this as? ReferenceInstruction)?.reference as? StringReference)?.string

@Suppress("unused")
val hideRatingPromptPatch = bytecodePatch(
    name = "Hide rating prompt",
    description = "Stops the app from asking for a rating.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(requireNativeLibs)

    extendWith("extensions/extension.mpe")

    execute {
        // The plugin's static Map -> HashMap converter reads each value's bytes.
        val converters = forEachMatchingMethod(
            { !it.type.startsWith("Lcom/google/") },
            { method ->
                AccessFlags.STATIC.isSet(method.accessFlags) &&
                    method.hasSignature("Ljava/util/HashMap;", "Ljava/util/Map;") &&
                    method.implementation?.instructions?.any {
                        val call = (it as? ReferenceInstruction)?.reference as? MethodReference
                        call?.definingClass == CONFIG_VALUE && call.name == "asByteArray"
                    } == true
            },
        ) { it.addInstructions(0, "invoke-static/range { p0 .. p0 }, $HIDE_RATING\nmove-result-object p0") }
        if (converters != 1) throw PatchException("Kontan Remote Config converter not found ($converters matches)")

        val patched = forEachMatchingMethod(
            { true },
            { method ->
                method.name == "onMethodCall" &&
                    method.implementation?.instructions?.any { it.string() == REQUEST_REVIEW } == true
            },
        ) { method ->
            val instructions = method.implementation!!.instructions.toList()
            // The result callback's class, and its success(Object) method.
            val success = instructions.firstNotNullOfOrNull { instruction ->
                ((instruction as? ReferenceInstruction)?.reference as? MethodReference)?.takeIf {
                    it.name == "success" && it.returnType == "V" &&
                        it.parameterTypes.map { type -> type.toString() } == listOf("Ljava/lang/Object;")
                }
            } ?: throw PatchException("Kontan review plugin result not found")

            // Where the requestReview branch casts its result callback.
            val branch = instructions.indexOfFirst { it.string() == REQUEST_REVIEW }
            val cast = (branch until minOf(branch + 6, instructions.size)).firstOrNull { index ->
                instructions[index].opcode == Opcode.CHECK_CAST &&
                    ((instructions[index] as ReferenceInstruction).reference as TypeReference).type == success.definingClass
            } ?: throw PatchException("Kontan review request not where expected")
            val result = (instructions[cast] as OneRegisterInstruction).registerA
            val empty = if (result == 0) 1 else 0

            method.addInstructions(
                cast + 1,
                """
                    const/4 v$empty, 0x0
                    invoke-virtual { v$result, v$empty }, ${success.definingClass}->success(Ljava/lang/Object;)V
                    return-void
                """,
            )
        }
        if (patched != 1) throw PatchException("Kontan review plugin not found ($patched matches)")
    }
}
