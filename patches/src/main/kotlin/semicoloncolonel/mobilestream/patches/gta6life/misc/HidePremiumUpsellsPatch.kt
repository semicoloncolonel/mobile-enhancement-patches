package semicoloncolonel.mobilestream.patches.gta6life.misc

import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.gta6life.shared.Constants
import semicoloncolonel.mobilestream.patches.gta6life.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch

// GTA 6 Life 1.2.19 sells an upgrade that removes ads, and asks for tips.
// Google Play does not sell to a re-signed app.
//
// First run: arrivalOfferAtTap picks the offer that follows the welcome screen.
//   It now picks none, and the app opens as it does when there is no offer.
// Offers that open on their own: noAdsProposalDue, milestoneProposalDue, and
//   tipProposalDue decide when one is due. None is.
// Offers that open on a tap, and the one after a full-screen ad: the functions
//   that open them do nothing.
// Settings: SettingsTop, the offer cards at the top, renders nothing. The row
//   that restores a purchase stays.
// Tip requests in the ad slots: useSupportDue now always answers no.
//
// Expo updates are turned off so that the patched bundle stays in use.

@Suppress("unused")
val hidePremiumUpsellsPatch = rawResourcePatch(
    name = "Hide premium upsells",
    description = "Hides the offers to remove ads and the requests for tips, and stops their purchase sheets from " +
        "opening, because Google Play does not sell to a patched app.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(requireNativeLibs, disableExpoUpdatesPatch)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        listOf("arrivalOfferAtTap", "noAdsProposalDue", "milestoneProposalDue", "SettingsTop").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.NULL)
        }
        listOf("tipProposalDue", "useSupportDue").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.FALSE)
        }
        listOf("openNoAdsSheet", "openMilestoneSheet", "openTipSheet", "openFullAdDoor").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.UNDEFINED)
        }
        file.writeBytes(bundle.toByteArray())
    }
}
