package semicoloncolonel.mobilestream.patches.betamaniac.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructionsWithLabels
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.betamaniac.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.closeActivityOnOpen

// Beta Maniac 0.18.0. Google Play does not sell to a re-signed app.
//
// First run: the last setup page offers Premium. For a Premium user the page
//   moves on as soon as it is shown. It now does that for everyone, once it is
//   on screen and while the setup is still open.
// Purchase screen: PaywallActivity closes when it opens.
//
// The consent screen and the Premium check itself do not change.

private const val ONBOARDING = "Lit/mirko/beta/onboarding/OnboardingActivity;"

@Suppress("unused")
val hidePremiumUpsellsPatch = bytecodePatch(
    name = "Hide premium upsells",
    description = "Skips the Premium offer during setup and closes the purchase screen, which cannot sell to a " +
        "patched app. Paid features stay locked.",
) {
    category("Interface")
    compatibleWith(Constants.PROMPTS_COMPATIBILITY)

    execute {
        // The offer page is the setup page that keeps the plans it sells.
        var page: String? = null
        val purchaseScreens = mutableListOf<String>()
        classDefForEach { classDef ->
            if (classDef.type.endsWith("/PaywallActivity;")) purchaseScreens += classDef.type
            if (classDef.fields.count { it.type.endsWith("/CharonPlan;") } >= 2 &&
                classDefByOrNull(classDef.superclass ?: "")?.fields?.any { it.type == ONBOARDING } == true
            ) {
                page = classDef.type
            }
        }
        val offer = page ?: throw PatchException("The Premium setup page was not found")

        // The method that runs when the page is shown reads the page's state, moves
        // on for a Premium user, and otherwise sets the button's text.
        fun Iterable<*>.references() = mapNotNull { (it as? ReferenceInstruction)?.reference }
        val shown = mutableClassDefBy(offer).methods.filter { method ->
            val calls = method.implementation?.instructions?.references().orEmpty().filterIsInstance<MethodReference>()
            method.returnType == "V" && method.parameterTypes.isEmpty() &&
                calls.any { it.definingClass == ONBOARDING && it.parameterTypes.isEmpty() && it.returnType == "V" } &&
                calls.any { it.definingClass == ONBOARDING && it.parameterTypes.singleOrNull() == "Ljava/lang/String;" }
        }.singleOrNull() ?: throw PatchException("The Premium setup page's check was not found")
        val instructions = shown.implementation!!.instructions.toList()
        val fields = instructions.references().filterIsInstance<FieldReference>()
        val state = instructions.firstOrNull { it.opcode == Opcode.IGET }
            ?.let { (it as ReferenceInstruction).reference as FieldReference }
            ?: throw PatchException("The setup page's state was not found")
        val setup = fields.first { it.type == ONBOARDING }
        val next = instructions.references().filterIsInstance<MethodReference>()
            .first { it.definingClass == ONBOARDING && it.parameterTypes.isEmpty() && it.returnType == "V" }

        shown.addInstructionsWithLabels(
            0,
            """
                iget v0, p0, ${state.definingClass}->${state.name}:I
                const/4 v1, 0x7
                if-lt v0, v1, :done
                iget-object v0, p0, ${setup.definingClass}->${setup.name}:$ONBOARDING
                if-eqz v0, :done
                invoke-virtual { v0 }, Landroid/app/Activity;->isFinishing()Z
                move-result v1
                if-nez v1, :done
                invoke-virtual { v0 }, $ONBOARDING->${next.name}()V
                :done
                return-void
            """,
        )

        closeActivityOnOpen(purchaseScreens.singleOrNull() ?: throw PatchException("Expected one purchase screen, found $purchaseScreens"))
    }
}
