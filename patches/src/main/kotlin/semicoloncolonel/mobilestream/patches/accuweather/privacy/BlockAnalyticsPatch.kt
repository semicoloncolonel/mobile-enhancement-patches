package semicoloncolonel.mobilestream.patches.accuweather.privacy

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.booleanOption
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.accuweather.shared.Constants
import semicoloncolonel.mobilestream.patches.accuweather.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.accuweather.shared.webFilterPatch
import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers
import semicoloncolonel.mobilestream.patches.shared.privacy.gatedAnalyticsKillSwitchesPatch

// ─────────────────────────────────────────────────────────────────────────────
// AccuWeather 21.2.3-1-rc and 21.2.1-1-rc.
//
// Data sale: the app's consent manager is Ketch, which runs in a web view and
// hands its US Privacy string to the app through usprivacy_updated_data. The
// app stores it where Google's ad SDK reads it. The string now always says
// you opted out of the sale of your data (its third character is Y), so ad
// requests carry the opt-out.
//
// Airship: see AirshipAlertsOnly.kt. Push alerts keep working.
//
// Analytics (off by default): the shared kill switches, which stop Firebase
// Analytics, and the tracker host blocklist, which also stops Airship's event
// upload.
// ─────────────────────────────────────────────────────────────────────────────

private const val EXTENSION = "Lsemicoloncolonel/mobilestream/extension/accuweather/KetchPrivacy;"

private object KetchUsPrivacyFingerprint : Fingerprint(
    name = "usprivacy_updated_data",
    parameters = listOf("Ljava/lang/String;"),
    returnType = "V",
)

@Suppress("unused")
val blockAnalyticsPatch: BytecodePatch = bytecodePatch(
    name = "Block AccuWeather analytics & tracking",
    description = "Blocks the tracking you choose in the patch options.",
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS, webFilterPatch, gatedAnalyticsKillSwitchesPatch { isOptionOn(blockAnalyticsPatch, "analytics") })

    extendWith("extensions/extension.mpe")

    booleanOption(
        key = "analytics",
        default = false,
        title = "Analytics and tracking services",
        description = "Stops the app's analytics and ad measurement services.",
    )
    booleanOption(
        key = "dataSale",
        default = true,
        title = "Opt out of data sale & sharing",
        description = "Tells ad partners that you opted out of the sale of your data.",
    )
    booleanOption(
        key = "airship",
        default = true,
        title = "Airship marketing",
        description = "Limits Airship to push alerts. Stops its analytics, in-app messages, and the subscription details the app sends it.",
    )

    execute {
        if (isOptionOn(blockAnalyticsPatch, "dataSale")) {
            KetchUsPrivacyFingerprint.method.addInstructions(
                0,
                """
                    invoke-static { p1 }, $EXTENSION->optOut(Ljava/lang/String;)Ljava/lang/String;
                    move-result-object p1
                """,
            )
        }
        if (isOptionOn(blockAnalyticsPatch, "airship")) limitAirshipToAlerts()
        if (isOptionOn(blockAnalyticsPatch, "analytics")) {
            blockTrackers()
            enableWebFilter("blockTrackers")
        }
    }
}
