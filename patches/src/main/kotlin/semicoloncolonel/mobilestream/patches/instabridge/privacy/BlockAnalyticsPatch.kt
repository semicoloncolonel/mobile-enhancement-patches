package semicoloncolonel.mobilestream.patches.instabridge.privacy

import app.morphe.patcher.patch.InstallerType
import app.morphe.patcher.patch.PatchAvailability
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.instabridge.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackersAtDns

// ─────────────────────────────────────────────────────────────────────────────
// Block Instabridge analytics & tracking (OPT-IN, default OFF, mount-only).
//
// Instabridge is a Wi-Fi/eSIM app that collects Wi-Fi scans and location, and it
// ships a wide analytics and data-monetization stack (static teardown of
// 26.12.7): Singular (attribution), Embrace (performance/session telemetry),
// Amplitude, Firebase Analytics, Meta App Events, and the bundled Mozilla
// browser's Glean telemetry.
// The shared host blocklist (BlockTrackers.kt) already covers singular.net,
// emb-api.com, the Amplitude hosts, app-measurement.com, and connect.facebook.net;
// this patch adds incoming.telemetry.mozilla.org there.
// These SDKs connect through okhttp3 (its public API is kept) and through their
// own clients, so both layers are used: blockTrackers() hooks URL.openConnection
// and OkHttp, and blockTrackersAtDns() fails any other client at name
// resolution. A blocked request looks like an offline network, which these SDKs
// already tolerate. The manifest kill switches turn off Firebase Analytics and
// Meta's auto-logged events and ad-ID collection.
//
// NOT touched: Adjoe, which also profiles app usage but runs the games that earn
// free data (GameRewardActivity), the Wi-Fi/eSIM core, Play Billing, the ad SDKs (ads are a
// separate concern), crash reporting, Pairip, and anything behind a paywall.
// This patch removes no paid feature and unlocks nothing. First-party endpoints
// are left alone.
//
// Mount-only: Instabridge cannot run as a re-signed build (Pairip key-import VM
// encryption; see Constants.kt), so the patch is offered only for a root mount,
// where the app runs normally. DEVICE-UNVERIFIED: not yet confirmed on a rooted
// device with a genuine Play install. Blocking is fail-safe (no crash path), so
// it ships experimental and off by default.
// ─────────────────────────────────────────────────────────────────────────────

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block Instabridge analytics & tracking",
    description = "Stops the app's analytics and attribution services. The games that earn free data keep working.",
    default = false,
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)

    // A re-signed install never starts (Pairip key-import VM encryption), so the
    // patch is offered only under a root mount, which keeps the app working.
    availability { installer, _ ->
        when (installer) {
            InstallerType.MOUNT -> PatchAvailability.DISABLED
            InstallerType.STANDARD, InstallerType.SHIZUKU -> PatchAvailability.UNAVAILABLE
        }
    }

    dependsOn(analyticsKillSwitchesPatch)

    extendWith("extensions/extension.mpe")

    execute {
        blockTrackers()
        blockTrackersAtDns()
    }
}
