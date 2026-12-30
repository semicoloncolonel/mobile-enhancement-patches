package semicoloncolonel.mobilestream.patches.kontan.ads

import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.kontan.shared.Constants
import semicoloncolonel.mobilestream.patches.kontan.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.misc.forEachMatchingMethod

// Kontan 1.5.3 is a Flutter app. Its ad slots (Zone_Top, Zone_middle_1, and
// Zone_middle_2) are Google Ad Manager banners, loaded through Google's
// google_mobile_ads plugin. The plugin builds the ad view in Java, attaches
// its AdListener, and calls loadAd on it. That listener passes the result to
// the app's Dart code.
//
// Every loadAd call on a banner in the plugin now goes to KontanAds.skipLoad
// instead. It requests nothing, and tells the view's own listener that the ad
// loaded. The app shows a grey loading box until then, and leaves the box in
// place when an ad fails, so reporting a failed ad would keep it on screen.
// The slot's size is fixed in the Dart code, so blank space remains there.
//
// R8 renamed the plugin's classes, so the calls are matched by Google's own
// class names, which are kept. Calls inside com.google are the ad SDK's and
// its mediation adapters', and are left alone.

private const val ADS = "Lcom/google/android/gms/ads/"
private const val SKIP_LOAD =
    "Lsemicoloncolonel/mobilestream/extension/kontan/KontanAds;->skipLoad(Ljava/lang/Object;Ljava/lang/Object;)V"

private val BANNER_VIEWS = setOf("${ADS}admanager/AdManagerAdView;", "${ADS}AdView;", "${ADS}BaseAdView;")

private fun Instruction.isBannerLoad(): Boolean {
    val reference = (this as? ReferenceInstruction)?.reference as? MethodReference ?: return false
    return reference.definingClass in BANNER_VIEWS && reference.name == "loadAd" &&
        reference.returnType == "V" && reference.parameterTypes.size == 1
}

@Suppress("unused")
val skipAdsPatch = bytecodePatch(
    name = "Skip ads",
    description = "Removes the ad banners in articles. Blank space remains where they were.",
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(requireNativeLibs)

    extendWith("extensions/extension.mpe")

    execute {
        var adManagerLoads = 0
        forEachMatchingMethod(
            { !it.type.startsWith("Lcom/google/") },
            { method -> method.implementation?.instructions?.any { it.isBannerLoad() } == true },
        ) { method ->
            // Snapshot: replaceInstruction mutates the live list.
            method.implementation!!.instructions.toList().forEachIndexed { index, instruction ->
                if (!instruction.isBannerLoad()) return@forEachIndexed
                val call = instruction as? FiveRegisterInstruction
                    ?: throw PatchException("Unexpected Kontan ad load call in ${method.definingClass}")
                method.replaceInstruction(index, "invoke-static { v${call.registerC}, v${call.registerD} }, $SKIP_LOAD")
                val target = (instruction as ReferenceInstruction).reference as MethodReference
                if (target.definingClass == "${ADS}admanager/AdManagerAdView;") adManagerLoads++
            }
        }
        // The app's three slots are all Ad Manager banners.
        if (adManagerLoads == 0) throw PatchException("Kontan ad banner load not found")
    }
}
