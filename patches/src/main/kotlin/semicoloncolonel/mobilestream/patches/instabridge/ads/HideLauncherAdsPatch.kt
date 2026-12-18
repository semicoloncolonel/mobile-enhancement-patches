package semicoloncolonel.mobilestream.patches.instabridge.ads

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.InstallerType
import app.morphe.patcher.patch.PatchAvailability
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.instabridge.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// ─────────────────────────────────────────────────────────────────────────────
// Hide launcher ads (OPT-IN, default OFF, mount-only).
//
// Instabridge bundles a Lawnchair-based launcher, and its home screen and
// all-apps list insert ad rows. The decision runs through one readable gate,
// com.android.launcher3.ads.LauncherAdsUtil.areAdsEnabled(boolean), called by
// LauncherHomeScreenAdHelper and AlphabeticalAppsList. Forcing it to report
// "ads off" takes the launcher's own no-ads path: no ad rows are inserted, and
// nothing waits on an ad, so there is no callback to hang on.
//
// This covers the launcher ad feed only. The Wi-Fi-app interstitial, app-open,
// and native ads run through separate obfuscated controllers and are not
// touched here (see instabridge-ad-strip-plan.md). It flips no premium or
// entitlement flag, so it unlocks nothing, and it leaves rewarded (free-data)
// ads alone. DEVICE-UNVERIFIED: not yet confirmed on a rooted device with a
// genuine Play install; it ships experimental and off by default.
// ─────────────────────────────────────────────────────────────────────────────

internal object AreAdsEnabledFingerprint : Fingerprint(
    definingClass = "Lcom/android/launcher3/ads/LauncherAdsUtil;",
    name = "areAdsEnabled",
    returnType = "Z",
    parameters = listOf("Z"),
)

@Suppress("unused")
val hideLauncherAdsPatch = bytecodePatch(
    name = "Hide launcher ads",
    description = "Removes the ad rows from the bundled launcher's home screen and app list.",
    default = false,
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)

    // Instabridge runs only under a root mount (Pairip key-import VM encryption;
    // see Constants.kt), so the patch is offered only there.
    availability { installer, _ ->
        when (installer) {
            InstallerType.MOUNT -> PatchAvailability.DISABLED
            InstallerType.STANDARD, InstallerType.SHIZUKU -> PatchAvailability.UNAVAILABLE
        }
    }

    execute {
        // areAdsEnabled(true) == ads should show; return false so the launcher
        // takes its no-ads path.
        AreAdsEnabledFingerprint.method.returnEarly("const/4 v0, 0x0\nreturn v0")
    }
}
