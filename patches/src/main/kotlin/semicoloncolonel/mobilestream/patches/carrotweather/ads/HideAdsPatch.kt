package semicoloncolonel.mobilestream.patches.carrotweather.ads

import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.FiveRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.carrotweather.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// CARROT Weather shows a banner "ad" to free users across its pages (the main
// forecast, alerts, daily details, and secret locations). These are the app's
// own joke drawables (AdHelper.adList: assassin_ad, sexbot_ad, girlfriend_ad,
// and so on), not a third-party ad network, and tapping one opens a Premium
// upsell.
//
// The banner is a single Compose composable, AdBannerKt.AdBanner, which takes
// an isMember callback and renders nothing when it returns true:
//
//     if (isMember()) { /* no ad */ } else { /* draw the banner */ }
//
// This forces that check to true at the one call site in the composable, so the
// app's own "member has no ad" path runs and the banner is never drawn. It does
// not touch any other membership check, so no Premium feature is unlocked.
//
// The location search, alerts, daily details, and secret locations screens, and
// the older main screen, draw the banner in an ImageView named fakeAdView. Each
// call that sets the visibility of one goes to the extension, which hides it.
// ─────────────────────────────────────────────────────────────────────────────

private const val AD_BANNER = "Lcom/grailr/carrotweather/ads/AdBannerKt;"

private const val HIDE_AD =
    "Lsemicoloncolonel/mobilestream/extension/carrotweather/CarrotUpsells;->hideAd(Landroid/widget/ImageView;I)V"
private const val IMAGE_VIEW = "Landroid/widget/ImageView;"

private fun Instruction.readsBanner() = opcode == Opcode.IGET_OBJECT &&
    ((this as ReferenceInstruction).reference as FieldReference).let {
        it.type == IMAGE_VIEW && it.name.startsWith("fakeAdView")
    }

private fun Instruction.setsVisibilityOf(register: Int) = opcode == Opcode.INVOKE_VIRTUAL &&
    ((this as ReferenceInstruction).reference as MethodReference).name == "setVisibility" &&
    (this as FiveRegisterInstruction).registerC == register

/** Hides every fakeAdView banner. Returns the classes that show one. */
private fun BytecodePatchContext.hideBannerViews(): Set<String> {
    val screens = mutableSetOf<String>()
    classDefForEach { classDef ->
        if (classDef.type.startsWith("Lcom/grailr/carrotweather/") &&
            classDef.methods.any { method -> method.implementation?.instructions?.any { it.readsBanner() } == true }
        ) {
            screens += classDef.type
        }
    }
    return screens.filterTo(mutableSetOf()) { type ->
        var hidden = false
        mutableClassDefBy(type).methods.forEach { method ->
            val instructions = method.implementation?.instructions?.toList() ?: return@forEach
            instructions.forEachIndexed { index, instruction ->
                if (!instruction.readsBanner()) return@forEachIndexed
                val banner = (instruction as TwoRegisterInstruction).registerA
                // The visibility is set right after the view is read.
                val call = (index + 1..minOf(index + 3, instructions.lastIndex))
                    .firstOrNull { instructions[it].setsVisibilityOf(banner) } ?: return@forEachIndexed
                val visibility = (instructions[call] as FiveRegisterInstruction).registerD
                method.replaceInstruction(call, "invoke-static { v$banner, v$visibility }, $HIDE_AD")
                hidden = true
            }
        }
        hidden
    }
}

@Suppress("unused")
val hideAdsPatch = bytecodePatch(
    name = "Block ads",
    description = "Hides the banner ad that the app shows to free users.",
) {
    category("Ads")
    compatibleWith(Constants.COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    execute {
        val method = mutableClassDefBy(AD_BANNER).methods.single { it.name == "AdBanner" }
        val instructions = method.implementation?.instructions?.toList()
            ?: throw PatchException("AdBanner has no code")

        // The isMember() result: the only Boolean.booleanValue() in the composable.
        val booleanValueIndex = instructions.indexOfFirst {
            it.opcode == Opcode.INVOKE_VIRTUAL &&
                ((it as? ReferenceInstruction)?.reference as? MethodReference)?.let { ref ->
                    ref.definingClass == "Ljava/lang/Boolean;" && ref.name == "booleanValue"
                } == true
        }
        if (booleanValueIndex < 0) throw PatchException("AdBanner membership check not found")

        val moveResult = instructions[booleanValueIndex + 1]
        if (moveResult.opcode != Opcode.MOVE_RESULT) {
            throw PatchException("AdBanner membership result not where expected")
        }
        val register = (moveResult as OneRegisterInstruction).registerA

        // Force the result to true, so the following "if member, skip the ad"
        // branch always skips the banner.
        method.addInstruction(booleanValueIndex + 2, "const/16 v$register, 0x1")

        val screens = hideBannerViews()
        listOf("search/LocationSearchActivity", "alerts/AlertsActivity", "daily/DailyDetailsActivity", "secret/SecretLocationsActivity")
            .filter { name -> screens.none { name in it } }
            .let { if (it.isNotEmpty()) throw PatchException("Banner not found on $it") }
    }
}
