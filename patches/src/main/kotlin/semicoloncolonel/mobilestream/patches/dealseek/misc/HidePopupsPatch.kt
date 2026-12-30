package semicoloncolonel.mobilestream.patches.dealseek.misc

import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.resourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import java.util.logging.Logger

// ─────────────────────────────────────────────────────────────────────────────
// DealSeek 1.64.0 — Hide pop-ups and the text-alert ask.
//
// DealSeek is an Expo / React Native app, and its screens are Hermes bytecode
// (version 98) in assets/index.android.bundle. The "popUps" option removes five
// of them there:
//
//   TrustPilotModal         asks for a review on Trustpilot.
//   AppStoreReviewModal     asks for a review in the Play Store.
//   shouldShowSpinPopup     decides whether the daily "spin the wheel" pop-up
//                           opens on its own; it now always answers no. The
//                           wheel itself is left in place.
//   present (the one that   opens the deal feedback survey when you come back
//   logs "deal_feedback_    from a store after opening a deal. It now does
//   modal_shown")           nothing.
//   PromotionalPopupSheet   the promotional offer / promo-code pop-up that
//                           opens on its own. It now renders nothing.
//
// The three modals render nothing, and the other two return at once.
//
// DealSeek 1.70 and later run most pop-ups through one gate, and three more
// functions are changed where the app has them:
//
//   isPopupEnabledFor       asks the server's pop-up settings whether a pop-up
//                           may open; it now always answers no. That covers the
//                           "turn notifications back on" ask after liking a
//                           deal, the prompt about an Amazon link you copied,
//                           the community intro and survey, the badge
//                           celebration, and the bonus-spin survey. The app
//                           update notice does not use this gate and still
//                           shows.
//   shouldShowGrandPrizeTakeover
//                           decides whether the giveaway's full-screen page
//                           opens at launch; it now always answers no.
//   PurchaseCheckPrompt     asks on a deal page whether you bought the item. It
//                           now renders nothing.
//
// The "sponsoredCards" option removes paid placements, where the app has them:
//
//   SponsoredExploreCard    a brand's ad in the Explore feed.
//   MembershipPlacementCard ads for paid memberships, such as Amazon Prime, in
//                           the feed.
//   AccountMembershipOffers the same ads on the Profile tab, which the app
//                           itself labels as advertisements.
//
// The "socialCards" option removes the cards with DealSeek's own TikTok and
// Instagram posts. The app filters the list of cards for a feed by type, and
// "social" becomes one more type that the filter drops.
//
// The "introScreens" option skips two screens at launch:
//
//   hasSeenTutorial         reads whether the welcome tutorial was finished. It
//                           answers yes without reading storage when
//                           shouldRevylSkipOnboardingNow, a switch for the
//                           app's own tests, is on. That check is now always on.
//   pickHolidayLoadingTheme picks the animated loading screen shown around
//                           holidays. It now picks none.
//
// The "textAlerts" option removes the marketing ask:
//
//   SmsPlacementCard        the in-feed card that asks for your phone number to
//                           get deal alerts by text. It now renders nothing, so
//                           the ask never appears; the phone-number form behind
//                           it (SmsPhoneNumberScreen) is left in place but is no
//                           longer reachable from the feed.
//
// The "emailScreen" option (experimental, off by default) skips the one-time
// email and text-alert opt-in screen shown after sign-up. That screen
// (EmailPreferenceScreen) is reached because getRootRoutingRedirect returns the
// "/(auth)/email-preference?next=<destination>" redirect while its
// shouldCollectEmailPreference flag is set. The flag is gated at one conditional
// jump: "JmpFalse <skip>, shouldCollectEmailPreference" (bytes b2 14 0a at
// offset 0xad of the function) jumps to the normal-routing path when the flag is
// false. Changing the opcode to an unconditional jump (ae 14 0a) always takes
// that path, so routing never detours through the opt-in screen and lands on the
// destination it was headed to. The screen itself is untouched, so it is still
// reachable from settings. Off by default because it edits startup routing and
// needs on-device confirmation.
//
// Expo updates are turned off so that the patched bundle stays in use
// (DisableExpoUpdatesPatch).
// ─────────────────────────────────────────────────────────────────────────────

private val hidePopupsInBundlePatch = rawResourcePatch {
    execute {
        val popUps = isOptionOn(hidePromptsAndPopupsPatch, "popUps")
        val textAlerts = isOptionOn(hidePromptsAndPopupsPatch, "textAlerts")
        val sponsoredCards = isOptionOn(hidePromptsAndPopupsPatch, "sponsoredCards")
        val socialCards = isOptionOn(hidePromptsAndPopupsPatch, "socialCards")
        val introScreens = isOptionOn(hidePromptsAndPopupsPatch, "introScreens")
        val emailScreen = isOptionOn(hidePromptsAndPopupsPatch, "emailScreen")
        if (!popUps && !textAlerts && !sponsoredCards && !socialCards && !introScreens && !emailScreen) {
            return@execute
        }
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        // Not every supported version has these functions.
        fun returnWherePresent(name: String, value: HermesBundle.Value) {
            if (bundle.hasFunction(name)) bundle.returnAtStart(name, value)
        }
        if (popUps) {
            bundle.returnAtStart("TrustPilotModal", HermesBundle.Value.NULL)
            bundle.returnAtStart("AppStoreReviewModal", HermesBundle.Value.NULL)
            bundle.returnAtStart("shouldShowSpinPopup", HermesBundle.Value.FALSE)
            bundle.returnAtStart("present", "deal_feedback_modal_shown", HermesBundle.Value.UNDEFINED)
            bundle.returnAtStart("PromotionalPopupSheet", HermesBundle.Value.NULL)
            returnWherePresent("isPopupEnabledFor", HermesBundle.Value.FALSE)
            returnWherePresent("shouldShowGrandPrizeTakeover", HermesBundle.Value.FALSE)
            returnWherePresent("PurchaseCheckPrompt", HermesBundle.Value.NULL)
        }
        if (sponsoredCards) {
            returnWherePresent("SponsoredExploreCard", HermesBundle.Value.NULL)
            returnWherePresent("MembershipPlacementCard", HermesBundle.Value.NULL)
            returnWherePresent("AccountMembershipOffers", HermesBundle.Value.NULL)
        }
        // Checked on 1.70.13, 1.71.0, and 1.72.0. Another version that differs
        // keeps its cards or screens, and the rest of the patch still applies.
        fun whereItMatches(what: String, edit: () -> Unit) = try {
            edit()
        } catch (e: PatchException) {
            Logger.getLogger("DealSeek").warning("$what: left as it is (${e.message})")
        }
        if (socialCards) whereItMatches("Social cards") { bundle.dropSocialCards() }
        if (introScreens) {
            whereItMatches("Welcome tutorial") { bundle.skipTutorial() }
            returnWherePresent("pickHolidayLoadingTheme", HermesBundle.Value.NULL)
        }
        if (textAlerts) {
            bundle.returnAtStart("SmsPlacementCard", HermesBundle.Value.NULL)
        }
        if (emailScreen) {
            // JmpFalse <skip>, shouldCollectEmailPreference  ->  Jmp <skip>
            bundle.replaceInstructions(
                "getRootRoutingRedirect",
                listOf("/(auth)/email-preference?next="),
                98,
                byteArrayOf(0xB2.toByte(), 0x14, 0x0A),
                byteArrayOf(0xAE.toByte(), 0x14, 0x0A),
            )
        }
        file.writeBytes(bundle.toByteArray())
    }
}

private fun bytesOf(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

/**
 * The card filter in useInterstitialConfig is
 *
 *   type !== "membership" && type !== "explore-feed" &&
 *       (type !== "giveaway" || features.giveaways)
 *
 * and reads the type three times. Read once, it leaves exactly the room that
 * one more comparison, type !== "social", needs.
 */
private fun HermesBundle.dropSocialCards() {
    val using = listOf("explore-feed", "giveaway")
    val old = code("_t", using)
    val giveaway = stringId("giveaway")
    val social = stringId("social")
    // The first comparison, up to its JmpFalse, and the read of
    // features.giveaways, which "Hide giveaways" may have changed already.
    val expected = old.size == 71 && old[0x10] == 0xB2.toByte() && old[0x18] == 0x91.toByte() &&
        old[0x2A] == 0x90.toByte() && old[0x35] == 0x34.toByte() && old[0x45] == 0x76.toByte()
    if (!expected) throw PatchException("The card filter has changed")
    val features = when (old[0x3C]) {
        0x45.toByte() -> bytesOf(0x45, 1) + old.copyOfRange(0x3E, 0x42)
        else -> bytesOf(0x96, 1, 0x96, 1, 0x96, 1)
    }
    val new = bytesOf(0xB2, 0x35, 1) + // JmpFalse end, r1
        bytesOf(0x91, 4) + old.copyOfRange(0x1A, 0x1E) + // LoadConstString r4, "explore-feed"
        bytesOf(0x19, 1, 3, 4) + // StrictNeq r1, r3, r4
        bytesOf(0xB2, 0x28, 1) +
        bytesOf(0x91, 4, social and 0xFF, (social ushr 8) and 0xFF, (social ushr 16) and 0xFF, social ushr 24) +
        bytesOf(0x19, 1, 3, 4) +
        bytesOf(0xB2, 0x1B, 1) +
        bytesOf(0x90, 4, giveaway and 0xFF, giveaway ushr 8) +
        bytesOf(0x19, 1, 3, 4) +
        bytesOf(0xB0, 0x10, 1) + // JmpTrue end, r1
        bytesOf(0x34, 3, 0) + // GetParentEnvironment r3
        bytesOf(0x3B, 3, 3, 0) + // LoadFromEnvironment r3, features
        features + // GetById r1, r3, "giveaways"
        bytesOf(0x76, 1) // end: Ret r1
    if (new.size != old.size - 0x10) throw PatchException("The card filter does not fit")
    writeCode("_t", using, 0x10, new)
}

/** Call1 r9, shouldRevylSkipOnboardingNow; JmpTrue r9 -> LoadConstTrue r9, twice; JmpTrue r9. */
private fun HermesBundle.skipTutorial() = replaceMaskedInstructions(
    "?anon_0_hasSeenTutorial",
    listOf("shouldRevylSkipOnboardingNow", "IS_COMPLETED"),
    98,
    intArrayOf(0x6C, 9, 9, 0x0B, 0xB0, -1, 9),
    intArrayOf(0x95, 9, 0x95, 9, -1, -1, -1),
)

// Part of hidePromptsAndPopupsPatch: changes the bundle only for the options
// that are on.
internal val hidePopupsPatch = resourcePatch {
    dependsOn(hidePopupsInBundlePatch, disableExpoUpdatesPatch)
}
