package semicoloncolonel.mobilestream.patches.redcross.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.redcross.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.gms.restoreAndroidClientHeaders

// Red Cross Emergency 5.5.1 creates its user record only after Firebase gives it
// a push token, and it cannot save a location without that record. Firebase
// Installations refuses a re-signed app, so there were no locations and no
// alerts. The request now carries the original certificate, which works with
// Google Play services too, when GmsCore support is off. The map still needs
// GmsCore support.

@Suppress("unused")
val fixAlertsPatch = bytecodePatch(
    name = "Fix alerts",
    description = "Lets the patched app register for push alerts. Google refuses the registration without it.",
) {
    category("Interface")
    compatibleWith(Constants.EMERGENCY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS)

    execute {
        restoreAndroidClientHeaders("com.cube.arc.hzd", "8c4edc5f4d37e986a62762354bc7535941fad89f")
    }
}
