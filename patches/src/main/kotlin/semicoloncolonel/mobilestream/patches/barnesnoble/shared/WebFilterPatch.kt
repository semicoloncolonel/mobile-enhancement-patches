package semicoloncolonel.mobilestream.patches.barnesnoble.shared

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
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
// Barnes & Noble 258 shows every screen as a web page in React Native's web
// view. Two web view clients handle them: RNCWebViewClient, and the client of
// RNCWebViewPool, which loads pages ahead of time. Both get a
// shouldInterceptRequest that asks BarnesNobleWebFilter first, and their page
// callbacks call BarnesNobleWebFilter.onPage. The filter does nothing until a
// patch turns on one of its switches.
// ─────────────────────────────────────────────────────────────────────────────

internal const val WEB_FILTER = "Lsemicoloncolonel/mobilestream/extension/barnesnoble/BarnesNobleWebFilter;"
private const val WEB_VIEW_CLIENT = "Landroid/webkit/WebViewClient;"
private const val WEB_VIEW_PACKAGE = "Lcom/reactnativecommunity/webview/"
private val INTERCEPT_PARAMETERS = listOf("Landroid/webkit/WebView;", "Landroid/webkit/WebResourceRequest;")
private val PAGE_PARAMETERS = listOf("Landroid/webkit/WebView;", "Ljava/lang/String;")

internal val webFilterPatch = bytecodePatch {
    extendWith("extensions/extension.mpe")

    execute {
        val clients = mutableListOf<String>()
        classDefForEach { classDef ->
            if (classDef.type.startsWith(WEB_VIEW_PACKAGE) && classDef.superclass == WEB_VIEW_CLIENT &&
                classDef.methods.none { it.name == "shouldInterceptRequest" }
            ) {
                clients += classDef.type
            }
        }
        if (clients.isEmpty()) throw PatchException("Barnes & Noble: React Native web view client not found")

        var hooked = 0
        clients.forEach { type ->
            val methods = mutableClassDefBy(type).methods
            val intercept = ImmutableMethod(
                type,
                "shouldInterceptRequest",
                INTERCEPT_PARAMETERS.map { ImmutableMethodParameter(it, null, null) },
                "Landroid/webkit/WebResourceResponse;",
                AccessFlags.PUBLIC.value,
                null,
                null,
                MutableMethodImplementation(4),
            ).toMutable()
            intercept.addInstructions(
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
            methods.add(intercept)

            methods.filter { method ->
                val parameters = method.parameterTypes.map { it.toString() }
                (method.name == "onPageFinished" && parameters == PAGE_PARAMETERS) ||
                    (method.name == "doUpdateVisitedHistory" && parameters == PAGE_PARAMETERS + "Z")
            }.forEach { method ->
                method.addInstructions(
                    0,
                    "invoke-static { p1, p2 }, $WEB_FILTER->onPage(Landroid/webkit/WebView;Ljava/lang/String;)V",
                )
                hooked++
            }
        }
        if (hooked == 0) throw PatchException("Barnes & Noble: web view page callbacks not found")
    }
}

private class WebFilterSwitchFingerprint(name: String) : Fingerprint(
    definingClass = WEB_FILTER,
    name = name,
    returnType = "Z",
)

/** Turns on one of BarnesNobleWebFilter's switches. */
internal fun BytecodePatchContext.enableWebFilter(switch: String) {
    WebFilterSwitchFingerprint(switch).method.returnEarly("const/4 v0, 0x1\nreturn v0")
}
