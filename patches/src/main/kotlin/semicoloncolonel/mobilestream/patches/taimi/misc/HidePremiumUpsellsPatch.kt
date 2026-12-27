package semicoloncolonel.mobilestream.patches.taimi.misc

import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.taimi.shared.Constants
import semicoloncolonel.mobilestream.patches.taimi.shared.requireNativeLibs

// ─────────────────────────────────────────────────────────────────────────────
// Taimi 5.1.437. The upsells that Taimi shows without being asked:
//
//   Profile tab: SubscriptionBlock, one card for each plan. The footer below the
//     cards, which restores and manages a subscription, is a separate component.
//   Likes tab: UnBlurButton, BoostButton, and AdmirersPromoBanner, the floating
//     buttons and the banner that sell unblurring and Power Boost. Also the
//     Second Chance banner, which leads to the paid list of skipped profiles.
//   Trending tab: a tile that sells Power Boost. When the server sends
//     promoCards, two reducers put the id -1 first in the list, and that id is
//     drawn as the tile. They now see no promo cards.
//   Chats tab: the "Boost yourself" row, which looks like a chat. The function
//     that turns the server's promo threads into rows now sees no
//     powerBoostThread. It already handles a missing one.
//
// Google Play does not sell to a re-signed app, so the purchase screens that
// open on a tap are dead ends and no longer open. Nothing is unlocked: tapping a
// paid feature now does nothing.
//
//   openShopModal opens the main purchase screen. It is patched rather than its
//     caller openXlTrialActivation, whose body Hermes shares with 588 other
//     functions. It calls onCloseModal, when it is given one, as the screen does
//     when it is closed, because some screens wait for that.
//   The openers of the smaller purchase sheets return at once.
//   The Profile tab gets a Power Boost tile with a count of 0 when boosts are
//     locked. withLockedPowerBoost adds it to one list, and the component that
//     draws the tiles adds it again. The first now returns the member's own
//     features unchanged, and the second reads isPowerBoostLocked as false.
//
// These stay:
//   The sheet for running out of swipes. It can offer more swipes for a photo,
//     and a saved Action Reboot is used there.
//   The Power Boost sheet of a member who has boosts, which starts one.
//   The screen that Taimi shows at start when a subscription has expired,
//     because the app cannot continue without it.
//   Rows and cards for real people, such as visitors.
// ─────────────────────────────────────────────────────────────────────────────

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

private fun HermesBundle.id(text: String) = stringId(text).let { intArrayOf(it and 0xFF, it ushr 8) }

@Suppress("unused")
val hidePremiumUpsellsPatch = rawResourcePatch(
    name = "Hide premium upsells",
    description = "Hides the plan cards, promotions, and purchase screens, because Google Play purchases do not " +
        "work in a patched app. Paid features stay paid, and tapping one does nothing.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())

        listOf("SubscriptionBlock", "UnBlurButton", "BoostButton", "AdmirersPromoBanner").forEach {
            bundle.returnAtStart(it, HermesBundle.Value.NULL)
        }

        // hasPreview = selectSecondChancePreview(state).length > 0
        bundle.replaceInstructions(
            name = "useDataWithSecondChanceBanner",
            using = listOf("selectSecondChancePreview"),
            forVersion = 99,
            find = bytes(
                0x97, 0, // LoadConstZero r0
                0x1C, 2, 14, 0, // Greater r2, r14, r0
            ),
            replace = bytes(
                0x97, 0, // LoadConstZero r0
                0x96, 2, 0x96, 2, // LoadConstFalse r2
            ),
        )

        // if (promoCards.length) ids.unshift(-1), for the extended list
        bundle.replaceInstructionsInAny(
            name = "",
            using = listOf("promoCards", "some", "unshift"),
            forVersion = 99,
            find = bytes(
                0x44, 14, 18, 9, 0xB6, // GetByIdShort r14, r18, "length"
                0xB3, 39, 14, // JmpFalse +39, r14
            ),
            replace = bytes(
                0x93, 14, 0x10, 14, 14, // LoadConstUndefined r14; Mov r14, r14
                0xB3, 39, 14,
            ),
        )

        // if (promoCards.length) ids.unshift(-1), for the main list
        bundle.replaceInstructionsInAny(
            name = "",
            using = listOf("promoCards", "admirer", "unshift"),
            forVersion = 99,
            find = bytes(
                0x44, 4, 7, 3, 0xB6, // GetByIdShort r4, r7, "length"
                0xB3, 24, 4, // JmpFalse +24, r4
            ),
            replace = bytes(
                0x93, 4, 0x10, 4, 4, // LoadConstUndefined r4; Mov r4, r4
                0xB3, 24, 4,
            ),
        )

        // The function reads powerBoostThread twice: for its id, and for the row.
        val boost = bundle.id("powerBoostThread")
        for (register in listOf(7, 10)) {
            bundle.replaceInstructions(
                name = "preparePromoThreads",
                using = listOf("powerBoostThread"),
                forVersion = 99,
                find = bytes(0x45, register, 3, 7, *boost), // GetById r, r3, "powerBoostThread"
                replace = bytes(0x93, register, 0x93, register, 0x93, register), // LoadConstUndefined r
            )
        }

        // if (props.onCloseModal) props.onCloseModal(); return undefined
        val showModal = bundle.id("showModal")
        val onCloseModal = bundle.id("onCloseModal")
        bundle.replaceInstructions(
            name = "openShopModal",
            using = listOf("showModal", "SHOP_MODAL"),
            forVersion = 99,
            find = bytes(
                0x99, 0, // LoadThisNS r0
                0x44, 2, 0, 0, 0x78, // GetByIdShort r2, r0, "navigation"
                0x45, 1, 2, 1, *showModal, // GetById r1, r2, "showModal"
                0x02, 0, 0xF4, 0x16, 0, 0, 0x64, 0xB4, 2, 0, // NewObjectWithBufferLong r0
            ),
            replace = bytes(
                0x89, 1, 1, // LoadParam r1, 1
                0x45, 2, 1, 1, *onCloseModal, // GetById r2, r1, "onCloseModal"
                0x93, 0, // LoadConstUndefined r0
                0xB3, 7, 2, // JmpFalse +7 (to the Ret), r2
                0x6C, 2, 2, 0, // Call1 r2, r2, r0
                0x76, 0, // Ret r0
                0x10, 0, 0, // Mov r0, r0 (filler)
            ),
        )

        listOf(
            "openPowerBoostLocked",
            "openBoostBundles",
            "openInstantChatBundles",
            "openInstantChatUnlimitedBundles",
            "openSparksBundles",
            "openPersonalLikeBundles",
            "openStealthBundles",
            "openSecondChanceBundles",
            "openDoublePaywallBottomSheet",
            "openTaimiLocationsUpgradePromo",
            "openGoldPlusModal",
            "openShopFeatureList",
            "openMeTabShopOfferSheet",
            "openDiscountSellingModal",
        ).forEach { bundle.returnAtStart(it, HermesBundle.Value.UNDEFINED) }
        // One in FeatureHandler, which calls the other in PremiumNavigation.
        bundle.returnAtStartEvery("openExploreBundles", HermesBundle.Value.UNDEFINED)

        // return features
        bundle.replaceInstructions(
            name = "withLockedPowerBoost",
            using = listOf("boost", "standaloneFeaturesEnum"),
            forVersion = 99,
            find = bytes(
                0x89, 3, 2, // LoadParam r3, 2
                0xB4, 0x84, 0, 0, 0, 3, // JmpFalseLong +132, r3
            ),
            replace = bytes(
                0x76, 2, // Ret r2
                0x93, 3, 0x93, 3, // LoadConstUndefined r3 (filler)
                0x10, 3, 3, // Mov r3, r3 (filler)
            ),
        )

        // const { isPowerBoostLocked } = props
        bundle.replaceInstructions(
            name = "MeStandaloneFeaturesListHorizontal",
            using = listOf("isPowerBoostLocked"),
            forVersion = 99,
            find = bytes(0x45, 6, 6, 3, *bundle.id("isPowerBoostLocked")), // GetById r6, r6
            replace = bytes(0x96, 6, 0x96, 6, 0x96, 6), // LoadConstFalse r6
        )
        file.writeBytes(bundle.toByteArray())
    }
}
