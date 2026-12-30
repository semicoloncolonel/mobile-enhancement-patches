package semicoloncolonel.mobilestream.patches.citizen.privacy

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import semicoloncolonel.mobilestream.patches.citizen.shared.Constants
import semicoloncolonel.mobilestream.patches.citizen.shared.FINE_LOCATION
import semicoloncolonel.mobilestream.patches.citizen.shared.askForApproximateInsteadOf
import semicoloncolonel.mobilestream.patches.citizen.shared.removePermission
import semicoloncolonel.mobilestream.patches.citizen.shared.requireNativeLibs

// Android gives an app without ACCESS_FINE_LOCATION a position that is accurate
// to about 3 square kilometers. See LocationPermissions for how the app's
// requests for more are answered.
private val removePreciseLocationPatch = resourcePatch {
    execute { removePermission(FINE_LOCATION) }
}

@Suppress("unused")
val useApproximateLocationPatch = bytecodePatch(
    name = "Use approximate location only",
    description = "Removes precise location access and the prompts for it. Citizen sees only your general area, so " +
        "alerts about incidents close to you are less accurate. Safety Network contacts and Citizen agents also " +
        "see only that area, including in an emergency.",
    default = false,
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, removePreciseLocationPatch)

    execute { askForApproximateInsteadOf(FINE_LOCATION) }
}
