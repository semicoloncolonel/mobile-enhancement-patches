package semicoloncolonel.mobilestream.patches.barnesnoble.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.SETTINGS
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableSetting
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.settingsFilterPatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch

// ─────────────────────────────────────────────────────────────────────────────
// Barnes & Noble 258 has no dark colors. Its pages are web pages, which
// Android's Force Dark does not reach, so the two parts are darkened apart:
//
//   Pages: Android's web view darkens them itself once an app allows it, while
//     the app's theme is dark. The app's theme already follows the phone.
//   Top bar and tabs: their colors come from the settings file the app
//     downloads. BarnesNobleSettings changes them while the phone is dark.
// ─────────────────────────────────────────────────────────────────────────────

private const val WEB_VIEW = "Lcom/reactnativecommunity/webview/RNCWebView;"

@Suppress("unused")
val darkModePatch = bytecodePatch(
    name = "Dark mode",
    description = "Darkens the app while the phone is in dark mode. Needs Android 13 or later. " +
        "Android picks most of the colors, so some screens may look different from a designed dark theme.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, settingsFilterPatch, webFilterPatch)

    execute {
        val constructors = mutableClassDefBy(WEB_VIEW).methods.filter { it.name == "<init>" }
        if (constructors.isEmpty()) throw PatchException("Barnes & Noble: web view not found")
        constructors.forEach { constructor ->
            constructor.instructions.withIndex().filter { it.value.opcode == Opcode.RETURN_VOID }
                .map { it.index }.asReversed().forEach { index ->
                    constructor.addInstructions(
                        index,
                        "invoke-static { p0 }, $SETTINGS->onWebViewCreated(Landroid/webkit/WebView;)V",
                    )
                }
        }
        enableSetting("darkMode")
    }
}
