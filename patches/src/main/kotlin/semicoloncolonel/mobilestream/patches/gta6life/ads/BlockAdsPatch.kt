package semicoloncolonel.mobilestream.patches.gta6life.ads

import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.gta6life.shared.Constants
import semicoloncolonel.mobilestream.patches.gta6life.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.gta6life.shared.turnOnAdFreeMode
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch

// GTA 6 Life 1.2.19 (React Native, Hermes bytecode version 99) shows a banner
// above the tab bar, native ad cards in lists and articles, and full-screen ads
// between pages, from Google Mobile Ads and LevelPlay.
//
// The app turns its ads off in some countries. adsCutReason decides that, from
// the phone's region and the connection's country, and it now always answers
// "country". The app then stops before it asks for ad consent and before it
// starts either ad service, so no ad is requested. The purchase that removes
// ads is not touched, and the app does not take the user for a buyer.
//
// In those countries the app fills the ad slots with a request for a tip.
// useSupportDue decides that, and now always answers no.
//
// Expo updates are turned off so that the patched bundle stays in use.

@Suppress("unused")
val blockAdsPatch = rawResourcePatch(
    name = "Block ads",
    description = "Removes the banners, the ad cards in lists and articles, and the full-screen ads.",
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(requireNativeLibs, disableExpoUpdatesPatch)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        bundle.turnOnAdFreeMode()
        bundle.returnAtStart("useSupportDue", HermesBundle.Value.FALSE)
        file.writeBytes(bundle.toByteArray())
    }
}
