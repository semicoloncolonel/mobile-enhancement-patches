package semicoloncolonel.mobilestream.patches.kouponai.shared

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import org.w3c.dom.Element

// ─────────────────────────────────────────────────────────────────────────────
// Koupon 3.1.6 receives new JavaScript over the air through its own CodePush
// server (codepush-koupon.azurewebsites.net), several times a week. A
// downloaded bundle would replace the patched one in the APK, so every patch
// that edits the bundle depends on this one.
//
//   1. CodePushServerUrl points at a closed local port, so update checks fail
//      the way an offline check does and nothing is downloaded.
//   2. CodePushUpdateManager.getCurrentPackageBundlePath answers null, so
//      CodePush always loads the bundle that shipped in the APK, even when an
//      update was downloaded before the app was patched.
//
// The app then always runs the JavaScript of the APK it was patched from.
// ─────────────────────────────────────────────────────────────────────────────

private const val CLOSED_PORT = "http://127.0.0.1:9"

internal object CurrentPackageBundlePathFingerprint : Fingerprint(
    definingClass = "Lcom/microsoft/codepush/react/CodePushUpdateManager;",
    name = "getCurrentPackageBundlePath",
    parameters = listOf("Ljava/lang/String;"),
    returnType = "Ljava/lang/String;",
)

// 3.1.11 renames the CodePush classes, and the method above is part of the one
// that chooses the bundle file. That method asks for the downloaded package's
// folder first, and uses the APK's bundle when there is none.
internal object BundleFileFingerprint : Fingerprint(
    parameters = listOf("Ljava/lang/String;"),
    returnType = "Ljava/lang/String;",
    strings = listOf("assets://", "bundlePath"),
)

private val codePushServerPatch = resourcePatch {
    execute {
        var changed = 0
        document("res/values/strings.xml").use { document ->
            val strings = document.getElementsByTagName("string")
            for (i in 0 until strings.length) {
                val string = strings.item(i) as Element
                if (string.getAttribute("name") == "CodePushServerUrl") {
                    string.textContent = CLOSED_PORT
                    changed++
                }
            }
        }
        if (changed == 0) throw PatchException("Koupon: CodePushServerUrl not found")
    }
}

internal val disableCodePushPatch = bytecodePatch {
    dependsOn(codePushServerPatch)

    execute {
        val currentPackage = CurrentPackageBundlePathFingerprint.methodOrNull
        if (currentPackage != null) {
            currentPackage.addInstructions(
                0,
                """
                    const/4 v0, 0x0
                    return-object v0
                """.trimIndent(),
            )
            return@execute
        }

        BundleFileFingerprint.method.apply {
            val instructions = implementation!!.instructions.toList()
            val folder = instructions.indexOfFirst {
                it.opcode == Opcode.INVOKE_VIRTUAL &&
                    ((it as ReferenceInstruction).reference as MethodReference).let { call ->
                        call.parameterTypes.isEmpty() && call.returnType == "Ljava/lang/String;"
                    }
            }
            val result = instructions.getOrNull(folder + 1)
            if (folder < 0 || result?.opcode != Opcode.MOVE_RESULT_OBJECT) {
                throw PatchException("Koupon: downloaded bundle folder not found")
            }
            addInstruction(folder + 2, "const/16 v${(result as OneRegisterInstruction).registerA}, 0x0")
        }
    }
}
