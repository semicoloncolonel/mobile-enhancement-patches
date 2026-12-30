package semicoloncolonel.mobilestream.patches.shudder.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.shudder.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.respectRotationLockPatch

// Shudder 11.6.3 uses the Dice/Doris player. Sensor orientations follow the
// phone even when auto-rotate is off. The shared layer swaps them for the
// matching user orientations in the manifest and on setRequestedOrientation.

@Suppress("unused")
val respectRotationLockPatch = bytecodePatch(
    name = "Respect rotation lock",
    description = "Keeps the video from flipping between landscape sides while auto-rotate is off.",
) {
    category("Playback")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(respectRotationLockPatch)
}
