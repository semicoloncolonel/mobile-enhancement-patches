package semicoloncolonel.mobilestream.patches.gta6life.privacy

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.gta6life.shared.Constants
import semicoloncolonel.mobilestream.patches.gta6life.shared.requireNativeLibs
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackersAtDns

// ─────────────────────────────────────────────────────────────────────────────
// GTA 6 Life 1.2.19 (React Native, Hermes bytecode version 99) reports to its
// developer's server, stores.ariasolutions.fr, and to Sentry:
//
//   /app/counts      daily totals of what is used in the app, ad revenue, and
//                    where the install came from, with the phone's region.
//                    countsOn now answers no, and nothing is counted.
//   /app/first-open  the first launch, with the region and the install date.
//   /app/return      later visits, with the same details. Both senders now do
//                    nothing, and every caller ignores what they return.
//   Sentry           crashes, errors, and performance traces. sentryDsnFor
//                    returns the address to report to, and now always returns
//                    the empty text it uses for a development build. The app
//                    then leaves Sentry off, in JavaScript and native code.
//
// The shared host blocklist covers Sentry and the ad SDKs' trackers a second
// time. The app renames OkHttp, so the list is applied where hosts are resolved.
//
// The advertising ID permissions are removed, so Android gives the ad SDKs a
// zeroed ID.
//
// Left alone on purpose:
//   gta6-life.com/api/app-push, which registers the phone for news alerts. It is
//     only used after the notification permission is granted.
//   gta6-life.com/cdn-cgi/trace, which the app reads to learn the connection's
//     country. It uses that to hide content where it is blocked.
// ─────────────────────────────────────────────────────────────────────────────

private val AD_ID_PERMISSIONS = setOf(
    "android.permission.ACCESS_ADSERVICES_AD_ID",
    "android.permission.ACCESS_ADSERVICES_ATTRIBUTION",
    "android.permission.ACCESS_ADSERVICES_TOPICS",
    "com.google.android.gms.permission.AD_ID",
)

private val removeAdIdPermissionsPatch = resourcePatch {
    execute {
        document("AndroidManifest.xml").use { document ->
            val permissions = document.getElementsByTagName("uses-permission")
            (0 until permissions.length)
                .map { permissions.item(it) as Element }
                .filter { it.getAttribute("android:name") in AD_ID_PERMISSIONS }
                .forEach { it.parentNode.removeChild(it) }
        }
    }
}

/**
 * sentryDsnFor starts with LoadConstString r0, "" and returns r0 at its end,
 * after a production build has put the address in it. It now returns r0 at once.
 */
private fun HermesBundle.turnOffSentry() {
    if (version != 99) throw PatchException("Expected Hermes bytecode version 99, found $version")
    val name = "sentryDsnFor"
    val using = listOf("production")
    val empty = stringId("")
    val expected = byteArrayOf(0x90.toByte(), 0, (empty and 0xFF).toByte(), (empty ushr 8).toByte())
    if (!code(name, using).take(expected.size).toByteArray().contentEquals(expected)) {
        throw PatchException("GTA 6 Life's Sentry address check has changed")
    }
    writeCode(name, using, expected.size, byteArrayOf(0x76, 0)) // Ret r0
}

private val stopReportsPatch = rawResourcePatch {
    dependsOn(disableExpoUpdatesPatch)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        listOf("countsOn", "countSampled", "countAdRevenue").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.FALSE)
        }
        bundle.returnAtStart("count", "COUNTS_URL", HermesBundle.Value.FALSE)
        listOf("sendFirstOpen", "sendReturn").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.UNDEFINED)
        }
        bundle.turnOffSentry()
        file.writeBytes(bundle.toByteArray())
    }
}

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block GTA 6 Life analytics & tracking",
    description = "Stops the app's usage counts, launch reports, crash reports, and ad measurement.",
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, analyticsKillSwitchesPatch, removeAdIdPermissionsPatch, stopReportsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        blockTrackers()
        blockTrackersAtDns()
    }
}
