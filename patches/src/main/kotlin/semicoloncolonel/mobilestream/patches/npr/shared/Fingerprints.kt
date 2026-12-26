package semicoloncolonel.mobilestream.patches.npr.shared

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.BytecodePatchContext
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference

// Every web view in NPR 7.10.0 (articles, modules, sign-in) uses a
// WebViewClient that calls this on page start, page finish, and link taps.
internal object WebViewPageFingerprint : Fingerprint(
    definingClass = "Lorg/npr/gdpr/OTWebViewClient;",
    name = "sendConsentToWebView",
    returnType = "V",
    parameters = listOf("Landroid/webkit/WebView;"),
)

// 7.12.0 renames NPR's own classes. The same client is the only one that hands
// OneTrust's consent to a page.
private object RenamedWebViewPageFingerprint : Fingerprint(
    returnType = "V",
    parameters = listOf("Landroid/webkit/WebView;"),
    custom = { method, classDef ->
        classDef.superclass == "Landroid/webkit/WebViewClient;" &&
            method.callsMethod("getOTConsentJSForWebView")
    },
)

internal fun BytecodePatchContext.webViewPageMethod() =
    WebViewPageFingerprint.methodOrNull ?: RenamedWebViewPageFingerprint.method

internal fun Method.callsMethod(name: String) = implementation?.instructions?.any {
    ((it as? ReferenceInstruction)?.reference as? MethodReference)?.name == name
} == true

internal const val NPR_WEB_CLEANUP = "Lsemicoloncolonel/mobilestream/extension/npr/NprWebCleanup;"
