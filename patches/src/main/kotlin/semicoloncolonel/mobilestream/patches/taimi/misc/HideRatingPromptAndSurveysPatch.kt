package semicoloncolonel.mobilestream.patches.taimi.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly
import semicoloncolonel.mobilestream.patches.taimi.shared.Constants
import semicoloncolonel.mobilestream.patches.taimi.shared.requireNativeLibs

// Taimi 5.1.437 asks for ratings and surveys when its server sends an event:
//
//  - prompt_rate_app runs promoRateApp, which opens Taimi's own rating pop-up
//    or, when a server setting says so, Google Play's review sheet.
//  - show_survey_link runs showSurveyLink, which opens the survey sheet.
//
// Both now return at once. Taimi's rating pop-up also reaches Google Play's
// sheet through the StoreReview native module, whose requestReview now does
// nothing. R8 renames Play's review classes, so the shared "Hide rating prompt"
// has no call to match here.
//
// Surveys that arrive as a chat message or a notification open only when you
// tap them, and are left alone.

private val hidePromptEventsPatch = rawResourcePatch {
    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        listOf("promoRateApp", "showSurveyLink").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.UNDEFINED)
        }
        file.writeBytes(bundle.toByteArray())
    }
}

internal object RequestReviewFingerprint : Fingerprint(
    definingClass = "Lcom/oblador/storereview/StoreReviewModule;",
    name = "requestReview",
    parameters = listOf(),
    returnType = "V",
)

@Suppress("unused")
val hideRatingPromptAndSurveysPatch = bytecodePatch(
    name = "Hide rating prompt and surveys",
    description = "Stops the rate-this-app prompts and the survey pop-up.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, hidePromptEventsPatch)

    execute {
        RequestReviewFingerprint.method.returnEarly("return-void")
    }
}
