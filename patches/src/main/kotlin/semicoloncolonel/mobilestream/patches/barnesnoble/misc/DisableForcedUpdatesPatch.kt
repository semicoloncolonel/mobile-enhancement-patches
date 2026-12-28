package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.SETTINGS
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableSetting
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs

// Barnes & Noble 258's home page has a "Force Update Trigger" block. It opens
// an update page when the app is older than the block's minimumVersion, which
// is 1.0.0 as of December 2026, so it does nothing yet. The app sends each
// page's layout to its web view as a script. The minimum version is cleared
// there, and the block does nothing without one. The app's own version is not
// changed, because the pages also use it to choose features.

private object EvaluateScriptFingerprint : Fingerprint(
    definingClass = "Lcom/reactnativecommunity/webview/RNCWebView;",
    name = "evaluateJavascriptWithFallback",
    parameters = listOf("Ljava/lang/String;"),
    returnType = "V",
)

@Suppress("unused")
val disableForcedUpdatesPatch = bytecodePatch(
    name = "Disable forced updates",
    description = "Keeps the app usable if Barnes & Noble starts to require a newer version.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)
    extendWith("extensions/extension.mpe")

    execute {
        EvaluateScriptFingerprint.method.addInstructions(
            0,
            """
                invoke-static { p1 }, $SETTINGS->filterScript(Ljava/lang/String;)Ljava/lang/String;
                move-result-object p1
            """,
        )
        enableSetting("ignoreMinimumVersion")
    }
}
