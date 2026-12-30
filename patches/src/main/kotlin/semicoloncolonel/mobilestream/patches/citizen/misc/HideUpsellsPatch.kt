package semicoloncolonel.mobilestream.patches.citizen.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.extensions.InstructionExtensions.getInstruction
import app.morphe.patcher.extensions.InstructionExtensions.instructions
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.citizen.shared.Constants
import semicoloncolonel.mobilestream.patches.citizen.shared.requireNativeLibs

// Citizen 0.1323.0. The server turns most offers on through settings that the
// app reads as FeatureConfigValue classes, which keep their names. Each offer's
// switch now reads as off.
//
// Google Play does not sell to a re-signed app, so the purchase screens are dead
// ends. Each one closes as soon as it opens, so tapping a locked feature does
// nothing. Two of them are also steps of the first run, where closing would
// strand a new account. There they report that they are finished, which is what
// their own close button does.

private const val SETTINGS = "Lsp0n/citizen/data/variablesettings/"
private const val CONFIG = "${SETTINGS}FeatureConfigValue\$"

private val OFFER_SWITCHES = listOf(
    // The purchase screen that opens by itself on the home screen.
    "PaywallHomescreenTriggerConfig" to "getEnabled",
    // The limited-time offer on the profile, alerts, and incident screens.
    "PromoOfferConfig" to "getEnabled",
    // "Refer friends for free Plus" and the Safety Network offer on incidents.
    "PlusReferralConfig" to "getEnabled",
    "IdsUpsellBanner" to "getEnabled",
    // Offers on the map, on radio clips, and on the profile.
    "ClarityMasterSwitch" to "getMapTooltipPlusUpsellEnabled",
    "ClarityMasterSwitch" to "getRadioClipsPlusUpsellEnabled",
    "ClarityMasterSwitch" to "getSettingsPlusUpsellEnabled",
    "MonoSubscription" to "getShowPlusToPremiumProfileBanner",
    // "Upgrade to Premium" and "Upgrade to Plus" on the profile.
    "UpgradeBanner" to "getEnabled",
    // The offer in the settings for saved places.
    "CitizenPlusSafetyZonesConfig\$SettingsUpsell" to "getEnabled",
)

private const val PAYWALL = "Lsp0n/citizen/paywall/superwall/MultimonthPaywallActivity;"
private const val CAMPAIGN_PAYWALL = "Lsp0n/citizen/campaign/OnboardingOverridePaywallActivity;"
private const val INTRO = "Lsp0n/citizen/onboarding/modules/introcarousel/IntroCarouselActivity;"
private const val CLOSE = "invoke-virtual { v0 }, Landroid/app/Activity;->finish()V\nreturn-void"
private val PURCHASE_SCREENS = listOf(
    PAYWALL,
    CAMPAIGN_PAYWALL,
    "Lsp0n/citizen/paywall/promooffer/PromoOfferPaywallActivity;",
)

// The offer below a registered offender's details.
internal object OffenderUpsellFingerprint : Fingerprint(
    definingClass = "${SETTINGS}RegisteredOffendersConfig\$Upsell;",
    name = "getEnabled",
    returnType = "Z",
)

// The alerts screen's state: whether to show the Plus card, then its texts.
internal object AlertsUpsellStateFingerprint : Fingerprint(
    name = "<init>",
    custom = { method, _ ->
        method.parameterTypes.map(CharSequence::toString).let {
            it.size == 5 && it[0] == "Z" && it[2] == "Z" &&
                it[1] == "${SETTINGS}CitizenPlusNotificationControlConfig;" &&
                it[3] == "${CONFIG}PromoOfferConfig\$NotificationUpsell;"
        }
    },
)

// The incident screen's offer to control alerts with Plus. It answers null when
// there is nothing to show.
internal object IncidentAlertsUpsellFingerprint : Fingerprint(
    parameters = listOf(),
    strings = listOf("viewed_incident_notif_control_upsell"),
)

// The card at the bottom of the alert settings. The screen's state holds the
// card's texts and one boolean, which is true without Plus or Premium. The
// screen reads that boolean for each locked setting, and last of all to decide
// whether to draw the card. Only that last answer changes, so the settings stay
// locked.
private fun BytecodePatchContext.hideAlertSettingsCard() {
    val upsell = "${SETTINGS}CitizenPlusNotificationControlConfig\$NotificationSettingsUpsell;"
    var state: FieldReference? = null
    classDefForEach { classDef ->
        if (classDef.type.startsWith(SETTINGS) || classDef.fields.none { it.type == upsell }) return@classDefForEach
        classDef.fields.singleOrNull { it.type == "Z" }?.let { state = it }
    }
    val locked = state ?: throw PatchException("The state of the alert settings was not found")

    fun Instruction.readsLocked() = opcode == Opcode.IGET_BOOLEAN &&
        ((this as ReferenceInstruction).reference as FieldReference).let {
            it.definingClass == locked.definingClass && it.name == locked.name
        }
    val screens = mutableListOf<String>()
    classDefForEach { classDef ->
        if (classDef.type != locked.definingClass &&
            classDef.methods.any { method -> (method.implementation?.instructions?.count { it.readsLocked() } ?: 0) > 1 }
        ) {
            screens += classDef.type
        }
    }
    val screen = screens.singleOrNull() ?: throw PatchException("Expected one alert settings screen, found $screens")
    val method = mutableClassDefBy(screen).methods.single { method -> method.implementation?.instructions?.any { it.readsLocked() } == true }
    val last = method.instructions.indexOfLast { it.readsLocked() }
    val register = method.getInstruction<OneRegisterInstruction>(last).registerA
    method.addInstructions(last + 1, "const/16 v$register, 0x0")
}

private fun Instruction.calledMethod() = (this as? ReferenceInstruction)?.reference as? MethodReference

// Moves the first run on to its next step. R8 renamed the interface that does
// this and its methods, so both are read from the intro screen, which kept its
// name and calls the same one when it is done.
private fun BytecodePatchContext.nextStepCode(screen: String): String {
    val fields = classDefBy(screen).fields
    val nextStep = classDefBy(INTRO).methods
        .flatMap { it.implementation?.instructions?.toList() ?: listOf() }
        .filter { it.opcode == Opcode.INVOKE_INTERFACE }
        .mapNotNull { it.calledMethod() }
        .singleOrNull { call -> fields.any { it.type == call.definingClass } }
        ?: throw PatchException("The first run's next step was not found")
    val signal = fields.single { it.type == nextStep.definingClass }
    return """
        iget-object v1, v0, $screen->${signal.name}:${signal.type}
        invoke-interface { v1, v0 }, ${nextStep.definingClass}->${nextStep.name}(${nextStep.parameterTypes.single()})V
        return-void
    """
}

private fun BytecodePatchContext.closeOnOpen(screen: String) {
    val activity = mutableClassDefBy(screen)
    val onCreate = activity.methods.single { it.name == "onCreate" }
    val superCall = onCreate.instructions.indexOfFirst {
        (it.opcode == Opcode.INVOKE_SUPER || it.opcode == Opcode.INVOKE_SUPER_RANGE) &&
            it.calledMethod()?.name == "onCreate"
    }
    if (superCall < 0) throw PatchException("$screen does not call the inherited onCreate")

    val code = when (screen) {
        // Opens both as a step of the first run and everywhere else. onStart
        // begins by asking which of the two it is.
        PAYWALL -> {
            val isFirstRun = activity.methods.single { it.name == "onStart" }.instructions
                .mapNotNull { it.calledMethod() }
                .firstOrNull { it.definingClass == PAYWALL && it.returnType == "Z" && it.parameterTypes.isEmpty() }
                ?: throw PatchException("The purchase screen does not check for the first run")
            """
                invoke-virtual { v0 }, $PAYWALL->${isFirstRun.name}()Z
                move-result v1
                if-eqz v1, :close
                ${nextStepCode(screen)}
                :close
                $CLOSE
            """
        }
        CAMPAIGN_PAYWALL -> nextStepCode(screen)
        else -> CLOSE
    }
    onCreate.addInstructionsWithLabels(superCall + 1, "move-object/from16 v0, p0\n$code")
}

@Suppress("unused")
val hideUpsellsPatch = bytecodePatch(
    name = "Hide upsells",
    description = "Hides offers for Citizen Plus and Premium, and closes the purchase screens, which cannot sell " +
        "to a patched app. Tapping a locked feature does nothing.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    dependsOn(requireNativeLibs)

    execute {
        OFFER_SWITCHES.forEach { (config, getter) ->
            Fingerprint(definingClass = "$CONFIG$config;", name = getter, returnType = "Z").method.returnEarly(false)
        }
        OffenderUpsellFingerprint.method.returnEarly(false)
        // Parameter 1 shows the Plus card, and parameter 3 the limited-time offer.
        AlertsUpsellStateFingerprint.method.addInstructions(
            0,
            """
                const/4 p1, 0x0
                const/4 p3, 0x0
            """,
        )
        IncidentAlertsUpsellFingerprint.method.addInstructions(
            0,
            """
                const/4 v0, 0x0
                return-object v0
            """,
        )
        hideAlertSettingsCard()
        PURCHASE_SCREENS.forEach { closeOnOpen(it) }
    }
}
