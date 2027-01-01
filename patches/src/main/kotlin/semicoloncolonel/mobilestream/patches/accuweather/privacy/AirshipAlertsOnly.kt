package semicoloncolonel.mobilestream.patches.accuweather.privacy

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// ─────────────────────────────────────────────────────────────────────────────
// AccuWeather sends its push alerts through Airship. The alerts need
// two Airship features: push, and channel tags, which hold the alert types
// and places you follow. Everything else Airship does here is marketing or
// measurement: analytics events, in-app messages, the message center,
// contacts (named users), feature flags, and on-device AI.
//
// Airship's PrivacyManager answers every "is this feature on?" question from
// one method, which combines the stored features with the ones the server
// turned off. Its answer is now also limited to push and tags. Airship is
// obfuscated, so the class is found by its preference key, and the feature
// type by the PrivacyManager's constructor.
//
// The app also writes channel attributes through its AirshipAnalyticsHelper:
// your subscription status, whether it lapsed, and whether you own a Wear OS
// watch with the app. Those writes now do nothing. Tags are written elsewhere
// and are not touched.
// ─────────────────────────────────────────────────────────────────────────────

private const val ENABLED_FEATURES_KEY = "com.urbanairship.PrivacyManager.enabledFeatures"

// PrivacyManager.Feature flags: PUSH = 4, TAGS_AND_ATTRIBUTES = 32.
private const val ALERT_FEATURES = 0x24

private object AirshipPrivacyManagerFingerprint : Fingerprint(
    name = "<clinit>",
    strings = listOf(ENABLED_FEATURES_KEY),
)

// 21.2.3 also keeps a list of the attribute names, built in a static
// initializer, which must still run.
private object SubscriptionAttributeFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("user_subscription"),
    custom = { method, _ -> method.name != "<clinit>" },
)

private object LapsedAttributeFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("user_is_lapsed"),
    custom = { method, _ -> method.name != "<clinit>" },
)

private object GenericAttributeFingerprint : Fingerprint(
    returnType = "V",
    strings = listOf("Skipping attribute "),
)

private fun Method.callsInClass(definingClass: String, returnType: String) =
    implementation?.instructions?.any {
        val ref = (it as? ReferenceInstruction)?.reference as? MethodReference
        it.opcode == Opcode.INVOKE_VIRTUAL && ref?.definingClass == definingClass && ref.returnType == returnType
    } == true

internal fun BytecodePatchContext.limitAirshipToAlerts() {
    val manager = mutableClassDefBy(AirshipPrivacyManagerFingerprint.classDef.type)
    val feature = manager.methods.first { it.name == "<init>" }.parameterTypes.getOrNull(1)?.toString()
        ?: throw PatchException("Airship PrivacyManager constructor not found")
    val featureClass = classDefBy(feature)
    val and = featureClass.methods.firstOrNull { method ->
        method.returnType == feature &&
            method.parameterTypes.map { it.toString() } == listOf(feature) &&
            method.implementation?.instructions?.any { it.opcode == Opcode.AND_INT || it.opcode == Opcode.AND_INT_2ADDR } == true
    } ?: throw PatchException("Airship feature AND not found")

    // The effective features: no parameters, returns a feature, and reads the
    // stored features through the other such method.
    val effective = manager.methods.singleOrNull { method ->
        method.parameterTypes.isEmpty() && method.returnType == feature &&
            method.callsInClass(manager.type, feature)
    } ?: throw PatchException("Airship effective features method not found")

    val returns = effective.implementation!!.instructions.withIndex()
        .filter { it.value.opcode == Opcode.RETURN_OBJECT }.map { it.index }.reversed()
    val locals = effective.implementation!!.registerCount - 1
    returns.forEach { index ->
        val result = effective.getInstruction<OneRegisterInstruction>(index).registerA
        val (mask, value) = (0 until minOf(locals, 16)).filter { it != result }.take(2)
            .also { if (it.size < 2) throw PatchException("No spare registers in Airship features") }
        effective.addInstructions(
            index,
            """
                new-instance v$mask, $feature
                const/16 v$value, $ALERT_FEATURES
                invoke-direct { v$mask, v$value }, $feature-><init>(I)V
                invoke-virtual { v$result, v$mask }, $feature->${and.name}($feature)$feature
                move-result-object v$result
            """,
        )
    }

    listOf(SubscriptionAttributeFingerprint, LapsedAttributeFingerprint, GenericAttributeFingerprint)
        .forEach { it.method.returnEarly("return-void") }
}
