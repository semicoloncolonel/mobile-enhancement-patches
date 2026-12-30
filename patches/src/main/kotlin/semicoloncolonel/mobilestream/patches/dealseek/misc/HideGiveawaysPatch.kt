package semicoloncolonel.mobilestream.patches.dealseek.misc

import app.morphe.patcher.patch.rawResourcePatch
import app.morphe.patcher.patch.resourcePatch
import semicoloncolonel.mobilestream.patches.dealseek.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch

// ─────────────────────────────────────────────────────────────────────────────
// DealSeek 1.72.0: Hide giveaways.
//
// DealSeek does not run giveaways in every country, and it asks the selected
// country's features.giveaways before it shows any part of them: the giveaway
// cards in the feeds, the daily spin wheel on Top Deals, the holiday spin
// banner and Profile card, the full-screen giveaway page, and the giveaway
// screens themselves. All 29 reads of that property now give false.
//
// The Weekly Giveaway button on the home screen is the one part that does not
// ask. The filter for the row of buttons always keeps the button whose id is
// "weekly-giveaway":
//
//   GetByIdShort  r5, r4, "id"
//   LoadConstString  r2, "weekly-giveaway"
//   StrictEq  r2, r5, r2
//   JmpTrue  <keep>, r2
//
// r5 already holds the id from the comparison before it, so the read makes room
// to return false for that button instead.
// ─────────────────────────────────────────────────────────────────────────────

private const val GIVEAWAY_READS = 29

private val hideGiveawaysInBundlePatch = rawResourcePatch {
    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        bundle.readAsFalse("giveaways", GIVEAWAY_READS)

        val id = bundle.stringId("weekly-giveaway")
        val load = intArrayOf(0x91, 2, id and 0xFF, (id ushr 8) and 0xFF, (id ushr 16) and 0xFF, id ushr 24)
        bundle.replaceMaskedInstructions(
            "t1",
            listOf("weekly-giveaway", "curated_collections"),
            98,
            intArrayOf(0x44, 5, 4, -1, -1) + load + intArrayOf(0x17, 2, 5, 2, 0xB0, 0x0D, 2),
            load +
                intArrayOf(0xD5, 0x0C, 5, 2) + // JStrictNotEqual <next>, r5, r2
                intArrayOf(0x96, 2, 0x76, 2) + // LoadConstFalse r2; Ret r2
                intArrayOf(0x96, 2, 0x96, 2), // next: fills the room that is left
        )
        file.writeBytes(bundle.toByteArray())
    }
}

@Suppress("unused")
val hideGiveawaysPatch = resourcePatch(
    name = "Hide giveaways",
    description = "Removes the giveaways, the daily spin wheel, and the cards and banners that promote them.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMMUNITY_COMPATIBILITY)

    dependsOn(hideGiveawaysInBundlePatch, disableExpoUpdatesPatch)
}
