package semicoloncolonel.mobilestream.patches.redcross.privacy

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.redcross.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers

// Red Cross Emergency 5.5.1 sends Firebase Analytics a
// record of the screens, guides, quizzes, and links you open. Collection is
// switched off in the manifest, and the shared host blocklist covers the
// uploads. Alerts arrive through the Red Cross's own server and Firebase
// Cloud Messaging, which are left alone, as is Crashlytics.

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block Red Cross analytics & tracking",
    description = "Stops Firebase Analytics. Alerts are not affected.",
) {
    category("Privacy")
    compatibleWith(Constants.EMERGENCY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS, analyticsKillSwitchesPatch)

    extendWith("extensions/extension.mpe")

    execute { blockTrackers() }
}
