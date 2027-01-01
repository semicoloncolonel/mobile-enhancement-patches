package semicoloncolonel.mobilestream.patches.accuweather.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import semicoloncolonel.mobilestream.patches.accuweather.shared.Constants
import semicoloncolonel.mobilestream.patches.accuweather.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.accuweather.shared.webFilterPatch
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// ─────────────────────────────────────────────────────────────────────────────
// AccuWeather 21.2.3 has three kinds of ads:
//
//   In the pages    the web view loads them, so AccuWeatherWebFilter refuses
//                   the ad networks' requests and closes the empty slots
//   Interstitial    Google's ads SDK, loaded by the method that logs "Loading
//                   interstitial ad with adUnitId", which now returns at once
//   App open        Google's ads SDK, loaded by the suspend function that logs
//                   "Loading ad: ", which now finishes at once, as it does
//                   itself for a country where the ad is turned off
//
// The app treats an ad that never loads as one with no fill.
// ─────────────────────────────────────────────────────────────────────────────

private object LoadInterstitialFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("Loading interstitial ad with adUnitId: "),
)

private object LoadAppOpenAdFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    strings = listOf("Country code excluded, do not load ad", "Loading ad: "),
)

@Suppress("unused")
val blockAdsPatch = bytecodePatch(
    name = "Block ads",
    description = "Removes the ads in the forecast pages, the full-screen ads, and the ad at launch.",
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS, webFilterPatch)

    extendWith("extensions/extension.mpe")

    execute {
        enableWebFilter("blockAds")
        LoadInterstitialFingerprint.method.returnEarly("return-void")

        // A suspend function that returns nothing returns kotlin.Unit, which is
        // renamed here: the one static field that holds its own class.
        val method = LoadAppOpenAdFingerprint.method
        val unit = method.instructions.mapNotNull { instruction ->
            ((instruction as? ReferenceInstruction)?.reference as? FieldReference)
                ?.takeIf { instruction.opcode == Opcode.SGET_OBJECT && it.definingClass == it.type }
        }.distinctBy { it.definingClass }.singleOrNull { reference ->
            classDefByOrNull(reference.definingClass)?.methods?.any { candidate ->
                candidate.name == "toString" && candidate.implementation?.instructions?.any {
                    (it as? ReferenceInstruction)?.reference.toString() == "kotlin.Unit"
                } == true
            } == true
        } ?: throw PatchException("AccuWeather: kotlin.Unit not found")
        method.addInstructions(
            0,
            """
                sget-object v0, ${unit.definingClass}->${unit.name}:${unit.type}
                return-object v0
            """,
        )
    }
}
