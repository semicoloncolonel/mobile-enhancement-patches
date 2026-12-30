package semicoloncolonel.mobilestream.patches.amc.misc

import semicoloncolonel.mobilestream.patches.amc.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.fixedRotationLockPatch

// AMC+ 3.10.0. The player asks for sensor orientations through OrientationModule
// (SENSOR and SENSOR_LANDSCAPE), which follow the phone even when auto-rotate is
// off. The older native build is not covered.

@Suppress("unused")
val respectRotationLockPatch = fixedRotationLockPatch(
    Constants.PLAYER_FEATURES_COMPATIBILITY,
    description = "Keeps the video from flipping between landscape sides while auto-rotate is off.",
)
