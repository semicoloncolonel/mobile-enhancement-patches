package semicoloncolonel.mobilestream.patches.nytimes.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import semicoloncolonel.mobilestream.patches.nytimes.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// Experimental. Forces the local news entitlement check to return true.
// The meter still counts free page views and the server may still withhold
// the full article body.
//
// Primary: matches any method whose name is isEntitledForNews or
// isSubscribedForNews, or that references either string. This covers builds
// where the method kept its original name.
//
// Fallback (12.5.0+): the entitlement methods are R8-renamed. The stable
// library method UserSubscription.hasActiveEntitlement(UserSubscriptionEntitlement)
// is the decision the renamed callers use. Forcing it true unlocks every
// entitlement check (news, cooking, games, athletic).
//
// Meter backup (living): MeterServiceResponse.getGranted / getHitPaywall are forced so
// the client treats the meter response as allowed even if the entitlement
// force misses. The server still counts the view; this only changes the
// client decision.

private const val RETURN_TRUE = "const/4 v0, 0x1\nreturn v0"
private const val RETURN_FALSE = "const/4 v0, 0x0\nreturn v0"

internal object IsEntitledForNewsFingerprint : Fingerprint(
    custom = { method, _ ->
        val name = method.name
        name == "isEntitledForNews" || name == "isSubscribedForNews" ||
            method.implementation?.instructions?.any { instruction ->
                instruction.opcode == Opcode.CONST_STRING &&
                    (instruction as? ReferenceInstruction)?.reference is StringReference &&
                    run {
                        val s = ((instruction as ReferenceInstruction).reference as StringReference).string
                        s.contains("isEntitledForNews") || s.contains("isSubscribedForNews")
                    }
            } == true
    },
)

internal object HasActiveEntitlementFingerprint : Fingerprint(
    definingClass = "Lcom/nytimes/android/subauth/core/database/userdata/subscription/UserSubscription;",
    returnType = "Z",
    parameters = listOf("Lcom/nytimes/android/subauth/core/database/userdata/subscription/UserSubscriptionEntitlement;"),
    custom = { method, _ -> method.name == "hasActiveEntitlement" },
)

internal object MeterGrantedFingerprint : Fingerprint(
    definingClass = "Lcom/nytimes/android/meter/MeterServiceResponse;",
    returnType = "Z",
    custom = { method, _ -> method.name == "getGranted" },
)

internal object MeterHitPaywallFingerprint : Fingerprint(
    definingClass = "Lcom/nytimes/android/meter/MeterServiceResponse;",
    returnType = "Z",
    custom = { method, _ -> method.name == "getHitPaywall" },
)

@Suppress("unused")
val unlockPremiumFeaturesPatch = bytecodePatch(
    default = false,
    name = "Unlock premium features",
    description = "Experimental. Forces the local entitlement check to return " +
        "true. On builds where isEntitledForNews is R8-renamed, falls back to " +
        "UserSubscription.hasActiveEntitlement. Also forces the meter response " +
        "to report granted and not hit paywall. The server may still withhold " +
        "the full article body.",
) {
    category("Interface")
    compatibleWith(Constants.UNLOCK_COMPATIBILITY)

    execute {
        // Primary: original named method, if it still exists.
        IsEntitledForNewsFingerprint.methodOrNull?.returnEarly(RETURN_TRUE)

        // Fallback: stable library method the renamed callers use.
        HasActiveEntitlementFingerprint.method.returnEarly(RETURN_TRUE)

        // Meter backup: client treats the response as allowed.
        MeterGrantedFingerprint.method.returnEarly(RETURN_TRUE)
        MeterHitPaywallFingerprint.method.returnEarly(RETURN_FALSE)
    }
}
