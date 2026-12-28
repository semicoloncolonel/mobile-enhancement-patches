package semicoloncolonel.mobilestream.patches.barnesnoble.privacy

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs

// Barnes & Noble 258 passes webviewDebuggingEnabled: true to every web view. A
// computer connected with USB debugging can then read and control its pages,
// including the sign-in page. The value is replaced with false.

private object SetWebViewDebuggingFingerprint : Fingerprint(
    definingClass = "Lcom/reactnativecommunity/webview/RNCWebViewManagerImpl;",
    name = "setWebviewDebuggingEnabled",
    parameters = listOf("Lcom/reactnativecommunity/webview/RNCWebViewWrapper;", "Z"),
    returnType = "V",
)

@Suppress("unused")
val disablePageDebuggingPatch = bytecodePatch(
    name = "Disable page debugging",
    description = "Stops a computer connected with USB debugging from reading the app's pages. " +
        "Barnes & Noble leaves this on in the released app.",
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)

    execute {
        SetWebViewDebuggingFingerprint.method.addInstructions(0, "const/4 p2, 0x0")
    }
}
