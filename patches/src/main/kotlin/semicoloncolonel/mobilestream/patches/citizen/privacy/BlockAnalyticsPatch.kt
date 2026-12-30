package semicoloncolonel.mobilestream.patches.citizen.privacy

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.citizen.shared.Constants
import semicoloncolonel.mobilestream.patches.citizen.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers

// Citizen 0.1323.0. Blocks third-party trackers via the shared layer.

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block Citizen analytics & tracking",
    description = "Stops third-party analytics and tracking.",
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(requireNativeLibs, analyticsKillSwitchesPatch)

    extendWith("extensions/extension.mpe")

    execute {
        blockTrackers()
    }
}
