package semicoloncolonel.mobilestream.patches.walmart.misc

import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn
import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.bytecodePatch
import semicoloncolonel.mobilestream.patches.walmart.shared.filterWalmartTempoModules
import semicoloncolonel.mobilestream.patches.walmart.shared.forceWalmartFlagsOff

// ─────────────────────────────────────────────────────────────────────────────
// Hide pop-ups.
//
// Walmart 26.42.2:
//
//   Flags        thank-you surveys and review requests, the thank-you
//                notification banner, the upgrade nudges, the home, cart,
//                search, and Services pharmacy tooltips and coach marks,
//                the holiday splash,
//                and the Qualtrics and help surveys. The keys in
//                ShoppingAdsFilter.isWalmartPopupKey read as off.
//   Nudges       sign-in, write-a-review, and survey nudges that arrive as
//                Tempo modules are dropped from the page.
//   Feedback     the "We'd love to hear what you think! Give feedback" row
//                on item, list, and content pages. Its view state is always
//                built with isEnabled false, and the row collapses.
//   Notification prompt
//                the "Get order and savings updates" sheet that asks for
//                notification access once after install. RootActivity queues
//                it as the in-app message "Post_Notifications_BottomSheet";
//                the observer that queues it returns at once. Notifications
//                can still be turned on in Android's settings, and the
//                thank-you page's own opt-in is not touched.
// ─────────────────────────────────────────────────────────────────────────────

// The RootActivity observer that queues the notification permission sheet.
internal object NotificationPromptQueueFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
    strings = listOf("Post_Notifications_BottomSheet"),
)

internal object FeedbackViewStateFingerprint : Fingerprint(
    definingClass = "Lcom/walmart/glass/tempo/shared/component/feedback/viewstate/a;",
    name = "<init>",
    returnType = "V",
    parameters = listOf("Z"),
)

// Part of hidePromptsAndPopupsPatch: runs only when its "popUps" option is on.
internal val hidePopupsPatch = bytecodePatch {
    extendWith("extensions/extension.mpe")

    execute {
        if (!isOptionOn(hidePromptsAndPopupsPatch, "popUps")) return@execute
        forceWalmartFlagsOff("isWalmartPopupKey")
        filterWalmartTempoModules("walmartNagModules")
        FeedbackViewStateFingerprint.method.addInstructions(0, "const/4 p1, 0x0")
        NotificationPromptQueueFingerprint.method.addInstructions(
            0,
            "sget-object v0, Lkotlin/Unit;->INSTANCE:Lkotlin/Unit;\nreturn-object v0",
        )
    }
}
