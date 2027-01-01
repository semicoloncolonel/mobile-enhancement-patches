package semicoloncolonel.mobilestream.patches.accuweather.shared

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod.Companion.toMutable
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.immutable.ImmutableMethod
import com.android.tools.smali.dexlib2.immutable.ImmutableMethodParameter
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// ─────────────────────────────────────────────────────────────────────────────
// AccuWeather 21.2.3 shows almost every screen as a page of accuweather.com in
// a web view. Two web view clients handle them: one for the app's own screens
// and one for news articles. Both are renamed, so they are found by their log
// texts. Each gets a shouldInterceptRequest that asks AccuWeatherWebFilter
// first, and each page load calls AccuWeatherWebFilter.onPage. The filter does
// nothing until a patch turns on one of its switches.
// ─────────────────────────────────────────────────────────────────────────────

internal const val WEB_FILTER = "Lsemicoloncolonel/mobilestream/extension/accuweather/AccuWeatherWebFilter;"
private const val WEB_VIEW_CLIENT = "Landroid/webkit/WebViewClient;"
private val INTERCEPT_PARAMETERS = listOf("Landroid/webkit/WebView;", "Landroid/webkit/WebResourceRequest;")

private object ScreenClientFingerprint : Fingerprint(
    name = "onPageFinished",
    strings = listOf("First pixel: "),
)

private object ArticleClientFingerprint : Fingerprint(
    name = "shouldOverrideUrlLoading",
    strings = listOf("Routing /app/deeplink out of the article WebView, uri=%s"),
)

internal val webFilterPatch = bytecodePatch {
    extendWith("extensions/extension.mpe")

    execute {
        listOf(ScreenClientFingerprint, ArticleClientFingerprint).forEach { fingerprint ->
            val client = mutableClassDefBy(fingerprint.classDef.type)
            if (client.superclass != WEB_VIEW_CLIENT || client.methods.any { it.name == "shouldInterceptRequest" }) {
                throw PatchException("AccuWeather: web view client changed")
            }
            val intercept = ImmutableMethod(
                client.type,
                "shouldInterceptRequest",
                INTERCEPT_PARAMETERS.map { ImmutableMethodParameter(it, null, null) },
                "Landroid/webkit/WebResourceResponse;",
                AccessFlags.PUBLIC.value,
                null,
                null,
                MutableMethodImplementation(4),
            ).toMutable()
            intercept.addInstructionsWithLabels(
                0,
                """
                    invoke-static { p2 }, $WEB_FILTER->intercept(Landroid/webkit/WebResourceRequest;)Landroid/webkit/WebResourceResponse;
                    move-result-object v0
                    if-eqz v0, :pass
                    return-object v0
                    :pass
                    invoke-super { p0, p1, p2 }, $WEB_VIEW_CLIENT->shouldInterceptRequest(Landroid/webkit/WebView;Landroid/webkit/WebResourceRequest;)Landroid/webkit/WebResourceResponse;
                    move-result-object v0
                    return-object v0
                """,
            )
            client.methods.add(intercept)

            // onPageCommitVisible runs at the first paint, before the page
            // finishes loading, so hidden elements are not seen first.
            listOf("onPageCommitVisible", "onPageFinished").forEach { name ->
                client.methods.single { it.name == name }.addInstructions(
                    0,
                    "invoke-static/range { p1 .. p2 }, $WEB_FILTER->onPage(Landroid/webkit/WebView;Ljava/lang/String;)V",
                )
            }
        }
    }
}

private class WebFilterSwitchFingerprint(name: String) : Fingerprint(
    definingClass = WEB_FILTER,
    name = name,
    returnType = "Z",
)

/** Turns on one of AccuWeatherWebFilter's switches. */
internal fun BytecodePatchContext.enableWebFilter(switch: String) {
    WebFilterSwitchFingerprint(switch).method.returnEarly("const/4 v0, 0x1\nreturn v0")
}
