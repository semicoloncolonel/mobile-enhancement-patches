package semicoloncolonel.mobilestream.patches.taimi.ads

import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.taimi.shared.Constants
import semicoloncolonel.mobilestream.patches.taimi.shared.requireNativeLibs

// Taimi 5.1.437 is React Native (Hermes bytecode version 99). Its ads are cards
// placed between the profiles you swipe. The server sends each one over the
// app's live connection, as a promotional_ads_card or promotional_ads_video_card
// event, and insertAdCard puts it two places ahead in the deck. insertAdCard is
// the only code that adds one. It now returns at once, which is what it already
// does for an event with no ad in it, so the deck never holds an ad card and no
// ad view is reported.
//
// Meta Audience Network and an AdMob app ID are in the APK, but no code in this
// version that loads an ad from either was found.
//
// Off by default like every Taimi patch: the re-signed app carries the ban risk
// described in Constants.

@Suppress("unused")
val removeAdsPatch = rawResourcePatch(
    name = "Remove ads",
    description = "Removes the ad cards between the profiles you swipe.",
    default = false,
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        bundle.returnAtStart("insertAdCard", HermesBundle.Value.UNDEFINED)
        file.writeBytes(bundle.toByteArray())
    }
}
