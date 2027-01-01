package semicoloncolonel.mobilestream.patches.redcross.misc

import semicoloncolonel.mobilestream.patches.redcross.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.gms.gmsCoreSupportPatch

@Suppress("unused")
val gmsCoreSupportPatch = gmsCoreSupportPatch(
    compatibility = Constants.EMERGENCY,
    appName = "Red Cross Emergency",
    packageName = "com.cube.arc.hzd",
    clonePackageName = "app.mobilestream.redcross",
    // SHA-1 of the original app signing certificate. The app's key was rotated
    // for Android 13 and up, but Google still knows it by the original one.
    signature = "8c4edc5f4d37e986a62762354bc7535941fad89f",
    launcherActivity = "Lcom/cube/arc/hzd/activities/OnboardingActivity;",
    // Google Maps refuses a re-signed app, so the shelter map is blank without
    // GmsCore. Alerts do not need it: see FixAlertsPatch.
    required = true,
    extraPatches = setOf(Constants.REQUIRE_NATIVE_LIBS),
)
