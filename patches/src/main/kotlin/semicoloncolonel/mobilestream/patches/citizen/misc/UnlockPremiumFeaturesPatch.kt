package semicoloncolonel.mobilestream.patches.citizen.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.returnEarly
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.citizen.shared.Constants

// Citizen 0.1323.0. SubscriptionRepository.isPlusUserWithPremiumBenefits and
// FreeEntitlementCampaign.isPremium are the local gates for premium UI.
// Force both true. Server-side Protect and other remote features remain gated.

internal object PlusPremiumFingerprint : Fingerprint(
    definingClass = "Lsp0n/citizen/data/user/SubscriptionRepository;",
    name = "isPlusUserWithPremiumBenefits",
    returnType = "Z",
)

internal object FreeEntitlementFingerprint : Fingerprint(
    definingClass = "Lsp0n/citizen/domain/models/campaign/FreeEntitlementCampaign;",
    name = "isPremium",
    returnType = "Z",
)

@Suppress("unused")
val unlockPremiumFeaturesPatch = bytecodePatch(
    name = "Unlock premium features",
    description = "Forces local premium gates to true. Server-side features remain gated.",
    default = false,
) {
    category("Misc")
    compatibleWith(Constants.COMPATIBILITY)

    execute {
        PlusPremiumFingerprint.method.returnEarly(true)
        FreeEntitlementFingerprint.method.returnEarly(true)
    }
}
