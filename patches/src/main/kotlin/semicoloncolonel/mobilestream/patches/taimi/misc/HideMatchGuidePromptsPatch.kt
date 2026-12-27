package semicoloncolonel.mobilestream.patches.taimi.misc

import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.taimi.shared.Constants
import semicoloncolonel.mobilestream.patches.taimi.shared.requireNativeLibs

// ─────────────────────────────────────────────────────────────────────────────
// Taimi 5.1.437. Match Guide (also named Taimi Guide, Cupid, Matchmaker, or AI
// assistant) likes profiles and sends messages for the member who turns it on.
// Taimi asks for that in four places:
//   the pop-ups over the deck, which the server triggers (auto_ping_overlay and
//     auto_ping_old_users_overlay);
//   the banner on the edit profile screen, shown while it has banner data;
//   the button on the Likes tab, shown while it has match data.
//
// Its settings screen stays, because that is where a member turns it off, and
// where Taimi's own switch to skip other people's automated likes and pings is.
// Nothing on the account is changed.
// ─────────────────────────────────────────────────────────────────────────────

@Suppress("unused")
val hideMatchGuidePromptsPatch = rawResourcePatch(
    name = "Hide AI Match Guide prompts",
    description = "Hides the pop-ups, banner, and button that ask you to let Taimi's AI like people and " +
        "message them for you. Its settings stay available, and your current choices do not change.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)

    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        listOf(
            "showAutoLikesOverlay",
            "showAutoPingForOldUsersOverlay",
            "selectCurrentUserAiAssistantBanner",
            "selectAIAssistantMatchData",
        ).forEach { bundle.returnAtStart(it, HermesBundle.Value.UNDEFINED) }
        file.writeBytes(bundle.toByteArray())
    }
}
