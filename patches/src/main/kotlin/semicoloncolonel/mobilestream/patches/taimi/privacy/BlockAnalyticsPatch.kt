package semicoloncolonel.mobilestream.patches.taimi.privacy

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly
import semicoloncolonel.mobilestream.patches.shared.privacy.analyticsKillSwitchesPatch
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackers
import semicoloncolonel.mobilestream.patches.shared.privacy.blockTrackersAtDns
import semicoloncolonel.mobilestream.patches.taimi.shared.Constants
import semicoloncolonel.mobilestream.patches.taimi.shared.requireNativeLibs

// ─────────────────────────────────────────────────────────────────────────────
// Taimi 5.1.437. What is covered, and how:
//
//   Firebase Analytics: the manifest kill switches, and the host blocklist.
//   Adjust, TikTok, Meta app events, Sentry: the host blocklist, at every
//     URL.openConnection() call. Adjust also never starts.
//   Taimi's performance metrics (metrics.taimi.com) and its batched usage
//     events (track.taimi.com/app/batch): both wait in the same kind of queue,
//     and addEventToQueue now returns at once, as it does when a queue is
//     switched off. Nothing is stored on the phone to be sent later.
//
// Taimi renames OkHttp, so the interceptor cannot attach. OkHttp still resolves
// hosts with InetAddress.getAllByName, so the blocklist is applied there.
//
// Adjust and the install call: on first start the app asks Adjust for its ID
// before it registers the install with Taimi (/android/install), and tries again
// five times when the answer is null. An Adjust that never started does not
// answer at all, so the install would never be registered. The native module
// now answers null, and the app registers the install without the Adjust ID.
//
// Left alone on purpose:
//   track.taimi.com as a whole, which also serves the install, device, and push
//     token calls.
//   Usage events that Taimi's servers ask for one at a time, not in a batch.
//     The server picks them, and it can switch batching off, in which case usage
//     events are sent as usual.
//   Crashlytics, Play Integrity, App Check, and key attestation.
// ─────────────────────────────────────────────────────────────────────────────

private val dropQueuedEventsPatch = rawResourcePatch {
    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        bundle.returnAtStart("addEventToQueue", HermesBundle.Value.UNDEFINED)
        file.writeBytes(bundle.toByteArray())
    }
}

internal object AdjustGetAdidFingerprint : Fingerprint(
    definingClass = "Lcom/adjust/nativemodule/Adjust;",
    name = "getAdid",
    parameters = listOf("Lcom/facebook/react/bridge/Callback;"),
    returnType = "V",
)

@Suppress("unused")
val blockAnalyticsPatch = bytecodePatch(
    name = "Block Taimi analytics & tracking",
    description = "Stops the app's analytics, ad measurement, and marketing services.",
    default = false,
) {
    category("Privacy")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs, analyticsKillSwitchesPatch, dropQueuedEventsPatch)
    extendWith("extensions/extension.mpe")

    execute {
        blockTrackers()
        blockTrackersAtDns()

        AdjustGetAdidFingerprint.method.returnEarly(
            """
                const/4 v0, 0x1
                new-array v0, v0, [Ljava/lang/Object;
                invoke-interface { p1, v0 }, Lcom/facebook/react/bridge/Callback;->invoke([Ljava/lang/Object;)V
                return-void
            """.trimIndent(),
        )
    }
}
