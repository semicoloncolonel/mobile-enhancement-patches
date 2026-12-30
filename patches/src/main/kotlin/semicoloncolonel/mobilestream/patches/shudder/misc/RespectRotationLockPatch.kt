package semicoloncolonel.mobilestream.patches.shudder.misc

import semicoloncolonel.mobilestream.patches.shudder.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.fixedRotationLockPatch

// Shudder 11.6.3. The Dice/Doris player and OrientationModule ask for sensor
// orientations, which follow the phone even when auto-rotate is off. The
// shared helper swaps them for the matching user orientations.

@Suppress("unused")
val respectRotationLockPatch = fixedRotationLockPatch(
    Constants.COMPATIBILITY,
    description = "Keeps the video from flipping between landscape sides while auto-rotate is off.",
)
