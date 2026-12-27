package semicoloncolonel.mobilestream.patches.taimi.misc

import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.taimi.shared.Constants
import semicoloncolonel.mobilestream.patches.taimi.shared.requireNativeLibs

// ─────────────────────────────────────────────────────────────────────────────
// Taimi 5.1.437. A profile card's name row draws Taimi's verified badge when the
// photo on the card is flagged as verified. Every photo seen so far had that flag
// off, also for people who passed the selfie check. Each profile the server sends
// does say whether the person passed it: verifications.pantomime is 1 when
// approved, 0 when not done, and -1 while it waits for review.
//
// The name row's mapStateToProps now reads that value instead:
//   isSparkFromMe: selectUserIsSparkFromMe(state, {userId})   (unchanged)
//   verified:      selectUserPantomime(state, {userId}) > null
// Compared with null, only 1 is greater, so 0, -1, and a missing value show no
// badge. Both selectors are in the same module and take the same argument, so
// the module is loaded once, which leaves room for the comparison.
// ─────────────────────────────────────────────────────────────────────────────

private fun bytes(vararg values: Int) = ByteArray(values.size) { values[it].toByte() }

private fun HermesBundle.id(text: String) = stringId(text).let { intArrayOf(it and 0xFF, it ushr 8) }

@Suppress("unused")
val showVerifiedBadgePatch = rawResourcePatch(
    name = "Show who is selfie-verified",
    description = "Shows the verified badge next to the name of everyone who passed Taimi's selfie check. " +
        "No badge means that the person has not passed it, not that the profile is fake.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        val spark = bundle.id("selectUserIsSparkFromMe")
        val card = bundle.id("selectCardVerified")
        val selfie = bundle.id("selectUserPantomime")

        bundle.replaceInstructions(
            name = "mapStateToProps",
            using = listOf("selectUserIsSparkFromMe", "selectCardVerified", "selectUserIsBestForYou"),
            forVersion = 99,
            find = bytes(
                0x5E, 6, 3, 4, // GetByIndex r6, r3, 4 (the user selectors)
                0x6E, 6, 4, 0, 6, // Call2 r6, r4, r0, r6
                0x45, 10, 6, 25, *spark, // GetById r10, r6, selectUserIsSparkFromMe
                0x01, 6, 0x1E, 0x11, 0x31, 0x7E, // NewObjectWithBuffer r6, {userId}
                0x52, 6, 9, 0, // PutOwnBySlotIdx r6, r9, 0
                0x6F, 6, 10, 0, 5, 6, // Call3 r6, r10, r0, r5, r6
                0x52, 2, 6, 14, // PutOwnBySlotIdx r2, r6, 14 (isSparkFromMe)
                0x5E, 6, 3, 8, // GetByIndex r6, r3, 8 (the card selectors)
                0x6E, 6, 4, 0, 6, // Call2 r6, r4, r0, r6
                0x45, 10, 6, 26, *card, // GetById r10, r6, selectCardVerified
                0x01, 6, 0x6E, 0x11, 0x31, 0x7E, // NewObjectWithBuffer r6, {id}
                0x52, 6, 11, 0, // PutOwnBySlotIdx r6, r11, 0
                0x6F, 6, 10, 0, 5, 6, // Call3 r6, r10, r0, r5, r6
                0x52, 2, 6, 15, // PutOwnBySlotIdx r2, r6, 15 (verified)
            ),
            // r1 and r11 are not read again before they are next written.
            replace = bytes(
                0x5E, 6, 3, 4, // GetByIndex r6, r3, 4
                0x6E, 6, 4, 0, 6, // Call2 r6, r4, r0, r6
                0x45, 10, 6, 25, *spark, // GetById r10, r6, selectUserIsSparkFromMe
                0x45, 11, 6, 26, *selfie, // GetById r11, r6, selectUserPantomime
                0x01, 6, 0x1E, 0x11, 0x31, 0x7E, // NewObjectWithBuffer r6, {userId}
                0x52, 6, 9, 0, // PutOwnBySlotIdx r6, r9, 0
                0x6F, 1, 10, 0, 5, 6, // Call3 r1, r10, r0, r5, r6
                0x52, 2, 1, 14, // PutOwnBySlotIdx r2, r1, 14 (isSparkFromMe)
                0x6F, 6, 11, 0, 5, 6, // Call3 r6, r11, r0, r5, r6
                0x94, 1, // LoadConstNull r1
                0x1C, 6, 6, 1, // Greater r6, r6, r1
                0x52, 2, 6, 15, // PutOwnBySlotIdx r2, r6, 15 (verified)
                0x10, 6, 6, // Mov r6, r6 (filler)
                0x93, 6, 0x93, 6, 0x93, 6, 0x93, 6, 0x93, 6, // LoadConstUndefined r6 (filler)
            ),
        )
        file.writeBytes(bundle.toByteArray())
    }
}
