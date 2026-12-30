package semicoloncolonel.mobilestream.patches.citizen.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.citizen.shared.Constants
import semicoloncolonel.mobilestream.patches.citizen.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.misc.gms.gmsCoreSupportPatch
import org.w3c.dom.Element

// Citizen 0.1323.0 offers "Continue with Google" through Credential Manager.
// Google answers only an app with Citizen's own certificate, so GmsCore presents
// the original package name and certificate instead. See GmsCoreSupportBuilder
// for the details. Phone-number and email sign-in do not use Google.

private const val PACKAGE = "sp0n.citizen"

// The app takes the name of its file provider from a string, which the shared
// patch does not rename. With "Clone app" on, two apps would claim that name,
// and the clone would not install beside Citizen. This runs last, when the
// manifest already has the clone's package name.
private val renameFileProviderPatch = resourcePatch {
    finalize {
        val target = document("AndroidManifest.xml").use { it.documentElement.getAttribute("package") }
        if (target == PACKAGE) return@finalize
        document("res/values/strings.xml").use { document ->
            val strings = document.getElementsByTagName("string")
            val name = (0 until strings.length)
                .map { strings.item(it) as Element }
                .firstOrNull { it.getAttribute("name") == "file_provider" }
                ?: throw PatchException("The name of Citizen's file provider was not found")
            name.textContent = target + name.textContent.removePrefix(PACKAGE)
        }
    }
}

private const val CREDENTIAL_PROVIDER = "Landroidx/credentials/playservices/CredentialProviderPlayServicesImpl;"
private const val NEW_SIGN_IN =
    "Landroidx/credentials/playservices/controllers/identitycredentials/getcredential/GetCredentialController;"

internal object GetCredentialFingerprint : Fingerprint(
    definingClass = CREDENTIAL_PROVIDER,
    name = "onGetCredential",
    returnType = "V",
    custom = { method, _ -> method.newSignInIndex() >= 0 },
)

private fun Method.newSignInIndex() = implementation?.instructions?.indexOfFirst {
    it.opcode == Opcode.NEW_INSTANCE && (it as ReferenceInstruction).reference.toString() == NEW_SIGN_IN
} ?: -1

// Citizen's Credential Manager library asks whether Play services is available
// once for each kind of credential, and Google sign-in comes last. The shared
// patch answers only the first question, so sign-in still went to the newer
// Google service, where GmsCore closes its account list at once. With "no" as
// the last answer, the library uses the older flow, which GmsCore supports.
private val useOlderSignInPatch = bytecodePatch {
    execute {
        GetCredentialFingerprint.method.apply {
            val result = instructions.take(newSignInIndex()).indexOfLast { it.opcode == Opcode.MOVE_RESULT }
            val call = (instructions[result - 1] as? ReferenceInstruction)?.reference as? MethodReference
            if (call?.name != "isAvailableOnDevice") {
                throw PatchException("The availability check before Google sign-in was not found")
            }
            val register = getInstruction<OneRegisterInstruction>(result).registerA
            replaceInstruction(result, "const/4 v$register, 0x0")
        }
    }
}

@Suppress("unused")
val gmsCoreSupportPatch = gmsCoreSupportPatch(
    compatibility = Constants.COMPATIBILITY,
    appName = "Citizen",
    packageName = PACKAGE,
    clonePackageName = "app.mobilestream.citizen",
    // SHA-1 of the app signing certificate.
    signature = "76a23f554da8e9747a2259e4df14ae324eddf364",
    launcherActivity = "Lsp0n/citizen/splash/SplashActivity;",
    extraPatches = setOf(requireNativeLibs, renameFileProviderPatch, useOlderSignInPatch),
)
