package semicoloncolonel.mobilestream.patches.barnesnoble.privacy

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.Constants
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.WEB_FILTER
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.barnesnoble.shared.webFilterPatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch
import semicoloncolonel.mobilestream.patches.shared.misc.filterJsRequests
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers

// ─────────────────────────────────────────────────────────────────────────────
// Barnes & Noble 258, a store app built by Tapcart. What is covered, and how:
//
//   Tapcart's usage events ("clickstream") and Sentry metrics: the functions
//     that add these two adapters return at once, so no event is built. The app
//     already handles their absence, as when its settings turn them off. Both
//     hosts are also blocked.
//   Firebase Analytics: the manifest kill switches.
//   Mixpanel and Sentry: the host blocklist, in Java, OkHttp, and JavaScript.
//   LaunchDarkly's usage events: blocked for JavaScript. Flags still load.
//   Google Tag Manager and the other listed trackers on the store's web pages:
//     the web view filter.
//
// Left alone on purpose: Klaviyo, which only takes back-in-stock sign-ups here,
// Clarip, which runs the privacy choices, Yotpo reviews, sign-in, checkout, and
// push. An over-the-air update would replace the edited bundle, so Expo's
// updates are off.
// ─────────────────────────────────────────────────────────────────────────────

private val dropAnalyticsAdaptersPatch = rawResourcePatch {
    dependsOn(disableExpoUpdatesPatch)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        bundle.returnAtStart("initClickStreamAdapter", HermesBundle.Value.UNDEFINED)
        bundle.returnAtStart("initSentryMetricsAdapter", HermesBundle.Value.UNDEFINED)
        file.writeBytes(bundle.toByteArray())
    }
}

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block Barnes & Noble analytics & tracking",
    description = "Stops the app's analytics and marketing services.",
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, analyticsKillSwitchesPatch, dropAnalyticsAdaptersPatch, webFilterPatch)
    extendWith("extensions/extension.mpe")

    execute {
        filterJsRequests(WEB_FILTER)
        blockTrackers()
        enableWebFilter("blockTrackers")
    }
}
