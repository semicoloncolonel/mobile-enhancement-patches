package semicoloncolonel.mobilestream.patches.accuweather.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.accuweather.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.gms.restoreAndroidClientHeaders

// AccuWeather 21.2.3 gets its severe weather alerts through Airship and Firebase
// Cloud Messaging. Firebase Installations refuses a re-signed app, so it never
// gets a push token, and no alert arrives. The request now carries the original
// certificate.

@Suppress("unused")
val fixAlertsPatch = bytecodePatch(
    name = "Fix alerts",
    description = "Lets the patched app register for push alerts. Google refuses the registration without it.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS)

    execute {
        restoreAndroidClientHeaders("com.accuweather.android", "9474bd7f671c570ca60bdea2e5ae794fa05aeb86")
    }
}
