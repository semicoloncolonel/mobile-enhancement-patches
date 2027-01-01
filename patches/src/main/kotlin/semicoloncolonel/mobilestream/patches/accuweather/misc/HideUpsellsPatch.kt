package semicoloncolonel.mobilestream.patches.accuweather.misc

import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.accuweather.shared.Constants
import semicoloncolonel.mobilestream.patches.accuweather.shared.enableWebFilter
import semicoloncolonel.mobilestream.patches.accuweather.shared.webFilterPatch

// ─────────────────────────────────────────────────────────────────────────────
// AccuWeather 21.2.3 advertises Premium+ on its pages: a button in the header,
// banners in the hourly list, a card among the lifestyle cards, and two entries
// in the menu. AccuWeatherWebFilter hides them.
//
// Every one of them, a locked feature, and the end of setup open the same page,
// /account/upsell. Google Play does not sell to a re-signed app, so that page
// is a dead end, and the filter presses its X. Premium features stay locked.
// ─────────────────────────────────────────────────────────────────────────────

@Suppress("unused")
val hideUpsellsPatch = bytecodePatch(
    name = "Hide premium upsells",
    description = "Hides the Premium+ buttons, banners, and purchase screen. Premium features stay locked.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    dependsOn(Constants.REQUIRE_NATIVE_LIBS, webFilterPatch)

    extendWith("extensions/extension.mpe")

    execute { enableWebFilter("hideUpsells") }
}
