package semicoloncolonel.mobilestream.patches.kontan.privacy

import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.kontan.shared.Constants
import semicoloncolonel.mobilestream.patches.kontan.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers

// ─────────────────────────────────────────────────────────────────────────────
// Block analytics & tracking (OPT-IN, default OFF).
//
// Kontan 1.5.3 reports screens and events to Firebase Analytics, and app start
// and network timings to Firebase Performance. Both are Java SDKs that the
// app's Dart code calls through Flutter plugins.
//
//   Firebase Analytics: turned off by the shared manifest switches.
//   Firebase Performance: turned off by its own manifest switch, which the
//     app's code cannot override.
//   Shared layer: the host blocklist on URL.openConnection(), which covers the
//     Java SDKs. Requests that the Dart code makes itself do not pass through
//     it.
//
// Not touched: sign-in, subscriptions, push notifications, Remote Config, and
// Firebase In-App Messaging.
// ─────────────────────────────────────────────────────────────────────────────

private const val PERFORMANCE_SWITCH = "firebase_performance_collection_deactivated"

private val disablePerformancePatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            val application = document.getElementsByTagName("application").item(0) as Element
            val metaData = application.getElementsByTagName("meta-data")
            val element = (0 until metaData.length).map { metaData.item(it) as Element }
                .firstOrNull { it.getAttribute("android:name") == PERFORMANCE_SWITCH }
                ?: document.createElement("meta-data").also {
                    it.setAttribute("android:name", PERFORMANCE_SWITCH)
                    application.appendChild(it)
                }
            element.setAttribute("android:value", "true")
        }
    }
}

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block Kontan analytics & tracking",
    description = "Stops Firebase Analytics and Firebase Performance.",
    default = false,
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(requireNativeLibs, analyticsKillSwitchesPatch, disablePerformancePatch)

    extendWith("extensions/extension.mpe")

    execute { blockTrackers() }
}
