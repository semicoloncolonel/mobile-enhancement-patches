package semicoloncolonel.mobilestream.patches.carrotweather.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import semicoloncolonel.mobilestream.patches.carrotweather.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.closeActivityOnOpen
import semicoloncolonel.mobilestream.patches.shared.misc.returnEarly

// CARROT Weather 2.5.2. PremiumActivity is the only purchase screen, and Google
// Play does not sell to a re-signed app.
//
// Menu: createMenuItems builds the menu with Premium as its first entry, which
//   is removed from the finished list.
// Purchase screen: openPremiumClub (the dialogs on Time Machine and Radar) does
//   nothing, and PremiumActivity closes if anything else opens it.
// Widgets: adding one without a membership opens the purchase screen from
//   WidgetActivity. A message says why the widget cannot be added, and Android
//   drops the unfinished widget.
//
// No membership check changes, so Premium features stay locked.

private const val APP = "Lcom/grailr/carrotweather"
private const val PERSISTENT_LIST = "Lkotlinx/collections/immutable/PersistentList;"
private const val CANCEL_WIDGET =
    "Lsemicoloncolonel/mobilestream/extension/carrotweather/CarrotUpsells;->cancelWidget(Landroid/app/Activity;)V"

@Suppress("unused")
val hidePremiumUpsellsPatch = bytecodePatch(
    name = "Hide premium upsells",
    description = "Removes Premium from the menu and closes the purchase screen, which cannot sell to a patched " +
        "app. Premium features stay locked.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    execute {
        val menu = mutableClassDefBy("$APP/main/views/MenuItemHelperKt;").methods.single { it.name == "createMenuItems" }
        val instructions = menu.implementation!!.instructions.toList()
        val listBuilt = instructions.indexOfLast {
            it.opcode == Opcode.INVOKE_STATIC &&
                ((it as ReferenceInstruction).reference as MethodReference).name == "persistentListOf"
        }
        val list = (instructions.getOrNull(listBuilt + 1) as? OneRegisterInstruction)
            ?.takeIf { listBuilt >= 0 && it.opcode == Opcode.MOVE_RESULT_OBJECT }?.registerA
            ?: throw PatchException("The menu's list was not found")
        val index = if (list == 0) 1 else 0
        menu.addInstructions(
            listBuilt + 2,
            """
                const/4 v$index, 0x0
                invoke-interface { v$list, v$index }, $PERSISTENT_LIST->removeAt(I)$PERSISTENT_LIST
                move-result-object v$list
            """,
        )

        mutableClassDefBy("$APP/main/MainViewModel;").methods.single { it.name == "openPremiumClub" }
            .returnEarly("return-void")
        closeActivityOnOpen("$APP/premium/PremiumActivity;")
        mutableClassDefBy("$APP/widgets/WidgetActivity;").methods.single { it.name == "showPremiumActivity" }
            .returnEarly("invoke-static { p0 }, $CANCEL_WIDGET\nreturn-void")
    }
}
