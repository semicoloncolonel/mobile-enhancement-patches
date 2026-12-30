package semicoloncolonel.mobilestream.patches.shudder.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.returnEarly
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.shudder.shared.Constants

// Shudder 11.6.3. Picture-in-picture is offered through
// PictureInPictureService.isPictureInPictureSupported. Force it true so PiP
// is available on devices that support the feature.

internal object PipSupportedFingerprint : Fingerprint(
    definingClass = "Lcom/diceplatform/doris/service/PictureInPictureService;",
    name = "isPictureInPictureSupported",
    returnType = "Z",
)

@Suppress("unused")
val enablePictureInPicturePatch = bytecodePatch(
    name = "Enable picture-in-picture",
    description = "Offers picture-in-picture on devices that support it.",
) {
    category("Playback")
    compatibleWith(Constants.COMPATIBILITY)

    execute {
        PipSupportedFingerprint.method.returnEarly(true)
    }
}
