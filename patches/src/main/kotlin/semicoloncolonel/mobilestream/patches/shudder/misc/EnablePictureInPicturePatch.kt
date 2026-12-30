package semicoloncolonel.mobilestream.patches.shudder.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.shudder.shared.Constants

// Shudder 11.6.3. The player enters picture-in-picture only while
// PictureInPictureService.isFeatureEnabled is set. The app's JavaScript sets it
// for each player through PlayerManagerConfigToggles.setPipEnabled, and a player
// with no value gets true. The patch turns every value into true. Casting turns
// the feature off through another method, which is not changed.
//
// isPictureInPictureSupported is not the switch: it only asks whether Android
// has the feature.

internal object SetPipEnabledFingerprint : Fingerprint(
    definingClass = "Lcom/vesper/sdk/android/ui/PlayerManagerConfigToggles;",
    name = "setPipEnabled",
    parameters = listOf("Z"),
    returnType = "V",
)

@Suppress("unused")
val enablePictureInPicturePatch = bytecodePatch(
    name = "Enable picture-in-picture (experimental)",
    description = "Keeps picture-in-picture on for every video. Not yet confirmed on a device.",
) {
    category("Playback")
    compatibleWith(Constants.PLAYER_FEATURES_COMPATIBILITY)

    execute {
        SetPipEnabledFingerprint.method.addInstruction(0, "const/4 p1, 0x1")
    }
}
