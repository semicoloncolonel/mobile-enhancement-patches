package semicoloncolonel.mobilestream.patches.plex.misc

import semicoloncolonel.mobilestream.patches.plex.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.fixedRotationLockPatch

// Plex 2026.22.0. OrientationDirectorModule.lockTo and the screen library
// (Screen.setScreenOrientation) ask for SENSOR_LANDSCAPE, which follows the
// phone even when auto-rotate is off.

@Suppress("unused")
val respectRotationLockPatch = fixedRotationLockPatch(
    Constants.COMPATIBILITY,
    description = "Keeps the video from flipping between landscape sides while auto-rotate is off.",
)
