package semicoloncolonel.mobilestream.patches.npr.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstruction
import app.morphe.patcher.extensions.InstructionExtensions.replaceInstruction
import app.morphe.patcher.patch.BytecodePatchContext
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.Method
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.NarrowLiteralInstruction
import com.android.tools.smali.dexlib2.iface.instruction.OneRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.instruction.TwoRegisterInstruction
import com.android.tools.smali.dexlib2.iface.instruction.formats.Instruction35c
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.MethodReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import semicoloncolonel.mobilestream.patches.npr.shared.Constants
import semicoloncolonel.mobilestream.patches.npr.shared.callsMethod

// NPR 7.10.0.
//
// "Hide Waze bar": the "Drive with Waze" bar at the top of the app is on
// unless you turn it off in settings. Its default is now off. The setting in
// NPR still turns it back on.
//
// "Hide donate buttons": the Donate buttons in the Home top bar, on the
// live-station module on Home, on station pages, and on a live stream's
// detail sheet. Station and
// story links to donate elsewhere in the app are not changed.

private const val WAZE_PREF = "Lorg/npr/one/waze/data/repo/WazePrefLiveData;"
private const val MATERIAL_BUTTON = "Lcom/google/android/material/button/MaterialButton;"
private const val DONATE_HIDER = "Lsemicoloncolonel/mobilestream/extension/npr/DonateButtonHider;"

internal object WazePrefFingerprint : Fingerprint(
    definingClass = WAZE_PREF,
    name = "<init>",
    strings = listOf("org.npr.one.waze.enable_bar"),
)

// 7.12.0 renames NPR's own classes, but not its strings or resource names.
internal object RenamedWazePrefFingerprint : Fingerprint(
    name = "<init>",
    strings = listOf("org.npr.one.waze.enable_bar"),
    custom = { method, _ -> method.callsMethod("getBoolean") },
)

internal object StationModuleDonateFingerprint : Fingerprint(
    definingClass = "Lorg/npr/one/modules/module/StationExpandableContainedView;",
    custom = { method, _ -> method.readsField("donateClickHandler") },
)

internal object StationPageViewCreatedFingerprint : Fingerprint(
    definingClass = "Lorg/npr/one/station/detail/view/StationDetailFragment;",
    custom = { method, _ ->
        method.implementation?.instructions?.any {
            it.opcode == Opcode.IPUT_OBJECT &&
                ((it as ReferenceInstruction).reference as FieldReference).name == "bDonate"
        } == true && method.name == "onViewCreated"
    },
)

// 7.12.0. Home's live-station module looks up its Donate button when it is made.
internal object RenamedStationModuleFingerprint : Fingerprint(
    name = "<init>",
    parameters = listOf("Landroid/content/Context;"),
    custom = { method, _ -> method.donateButtonField() != null },
)

internal object RenamedStationPageFingerprint : Fingerprint(
    definingClass = "Lorg/npr/one/station/detail/view/StationDetailFragment;",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
    custom = { method, _ -> method.donateButtonField() != null },
)

// 7.12.0. The entity that holds your station's donation link.
internal object UserOrgEntityFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("UserOrgEntity(orgId=", ", donationUrl="),
)

// The Home top bar's Donate button is shown when your station has a donation
// link and hidden when it does not.
internal object TopBarDonateFingerprint : Fingerprint(
    custom = { method, _ ->
        method.implementation?.instructions?.let { insns ->
            insns.any {
                it.opcode == Opcode.IGET_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).let { ref ->
                        ref.name == "donationUrl" && ref.definingClass.endsWith("/UserOrgEntity;")
                    }
            } && insns.any {
                (it as? ReferenceInstruction)?.reference.let { ref ->
                    ref is MethodReference && ref.name == "setVisibility"
                }
            }
        } == true
    },
)

// 7.12.0. The name is short, so it is matched as the whole string.
internal object RenamedStreamDonateStateFingerprint : Fingerprint(
    returnType = "Ljava/lang/Object;",
    custom = { method, _ -> method.donateStateIndex() != -1 },
)

internal object StreamDonateStateFingerprint : Fingerprint(
    strings = listOf("DONATE"),
    custom = { method, _ -> method.readsField("donationUrl") },
)

private fun Method.readsField(name: String) =
    implementation?.instructions?.any {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).name == name
    } == true

/** The index of the store that follows the lookup of the donateButton view, or -1. */
private fun Method.donateButtonStore(): Int {
    val instructions = implementation?.instructions?.toList() ?: return -1
    val lookup = instructions.indexOfFirst {
        it.opcode == Opcode.SGET && ((it as ReferenceInstruction).reference as FieldReference).name == "donateButton"
    }
    if (lookup == -1) return -1
    return (lookup + 1..minOf(lookup + 8, instructions.lastIndex))
        .firstOrNull { instructions[it].opcode == Opcode.IPUT_OBJECT } ?: -1
}

private fun Method.donateButtonField() = donateButtonStore().takeIf { it != -1 }?.let {
    (implementation!!.instructions.elementAt(it) as ReferenceInstruction).reference as FieldReference
}

private fun Method.donateStateIndex() = implementation?.instructions?.indexOfFirst {
    it.opcode == Opcode.CONST_STRING &&
        ((it as ReferenceInstruction).reference as StringReference).string == "DONATE"
} ?: -1

/** Replaces the first read of [field] with null. */
private fun MutableMethod.nullFieldRead(field: String) {
    val instructions = implementation!!.instructions.toList()
    val index = instructions.indexOfFirst {
        it.opcode == Opcode.IGET_OBJECT &&
            ((it as ReferenceInstruction).reference as FieldReference).name == field
    }
    if (index == -1) throw PatchException("$field read not found in $name")
    val register = (instructions[index] as TwoRegisterInstruction).registerA
    replaceInstruction(index, "const/4 v$register, 0x0")
}

@Suppress("unused")
val hideWazeBarPatch = bytecodePatch(
    name = "Hide Waze bar",
    description = "Turns off the \"Drive with Waze\" bar by default. You can turn it back on in the app's settings.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    execute {
        (WazePrefFingerprint.methodOrNull ?: RenamedWazePrefFingerprint.method).apply {
            val instructions = implementation!!.instructions.toList()
            val getBoolean = instructions.indexOfFirst {
                it.opcode == Opcode.INVOKE_INTERFACE &&
                    ((it as ReferenceInstruction).reference as MethodReference).name == "getBoolean"
            }
            if (getBoolean == -1) throw PatchException("getBoolean not found")
            val defaultRegister = (instructions[getBoolean] as Instruction35c).registerE
            // The one "true" that feeds both the default field and getBoolean.
            val trueIndex = (getBoolean downTo 0).firstOrNull { i ->
                val insn = instructions[i]
                insn.opcode == Opcode.CONST_4 &&
                    (insn as OneRegisterInstruction).registerA == defaultRegister &&
                    (insn as NarrowLiteralInstruction).narrowLiteral == 1
            } ?: throw PatchException("Waze bar default not found")
            replaceInstruction(trueIndex, "const/4 v$defaultRegister, 0x0")
        }
    }
}

@Suppress("unused")
val hideDonateButtonsPatch = bytecodePatch(
    name = "Hide donate buttons",
    description = "Hides the Donate buttons in the top bar, on Home, on station pages, and on live streams.",
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)

    extendWith("extensions/extension.mpe")

    execute {
        if (StationModuleDonateFingerprint.methodOrNull == null) {
            hideRenamedDonateButtons()
            return@execute
        }

        // Home's live-station module hides its button when there is no handler.
        StationModuleDonateFingerprint.method.nullFieldRead("donateClickHandler")

        // Station page: hide the button as soon as it is found.
        StationPageViewCreatedFingerprint.method.apply {
            val instructions = implementation!!.instructions.toList()
            val index = instructions.indexOfFirst {
                it.opcode == Opcode.IPUT_OBJECT &&
                    ((it as ReferenceInstruction).reference as FieldReference).name == "bDonate"
            }
            val register = (instructions[index] as TwoRegisterInstruction).registerA
            addInstruction(index + 1, "invoke-static { v$register }, $DONATE_HIDER->hide(Landroid/view/View;)V")
        }

        // Live stream detail sheet: the button is only offered when the
        // stream has a donation link.
        StreamDonateStateFingerprint.method.nullFieldRead("donationUrl")

        // Home top bar.
        TopBarDonateFingerprint.method.nullFieldRead("donationUrl")
    }
}

/** 7.12.0: the same four buttons, found without NPR's own names. */
private fun BytecodePatchContext.hideRenamedDonateButtons() {
    // Home's live-station module hides its button when there is no handler:
    // the handler is read, then the button, and then the handler is checked.
    val module = RenamedStationModuleFingerprint.method
    val button = module.donateButtonField()!!
    var hidden = 0
    mutableClassDefBy(module.definingClass).methods.filter { it.name != "<init>" }.forEach { method ->
        val instructions = method.implementation?.instructions?.toList() ?: return@forEach
        val read = instructions.indices.firstOrNull { i ->
            instructions[i].opcode == Opcode.IGET_OBJECT &&
                ((instructions[i] as ReferenceInstruction).reference as FieldReference).let {
                    it.name == button.name && it.definingClass == button.definingClass
                } && instructions.getOrNull(i + 1)?.opcode == Opcode.IF_NEZ
        } ?: return@forEach
        val handler = (instructions[read + 1] as OneRegisterInstruction).registerA
        method.addInstruction(read + 1, "const/16 v$handler, 0x0")
        hidden++
    }
    if (hidden != 1) throw PatchException("Station module's donate handler check: expected 1, found $hidden")

    // Station page.
    RenamedStationPageFingerprint.method.apply {
        val store = donateButtonStore()
        val register = (implementation!!.instructions.elementAt(store) as TwoRegisterInstruction).registerA
        addInstruction(store + 1, "invoke-static/range { v$register .. v$register }, $DONATE_HIDER->hide(Landroid/view/View;)V")
    }

    // Live stream detail sheet: the donation link is the last value read from
    // the stream before the button's state is made.
    RenamedStreamDonateStateFingerprint.method.apply {
        val instructions = implementation!!.instructions.toList()
        val index = (donateStateIndex() downTo 0).firstOrNull { i ->
            instructions[i].opcode == Opcode.IGET_OBJECT &&
                ((instructions[i] as ReferenceInstruction).reference as FieldReference).type == "Ljava/lang/String;" &&
                instructions[i + 1].opcode == Opcode.IF_EQZ
        } ?: throw PatchException("Stream donation link not found")
        val register = (instructions[index] as TwoRegisterInstruction).registerA
        replaceInstruction(index, "const/4 v$register, 0x0")
    }

    // Home top bar: the one place that reads a link from your station and then
    // shows or hides a button.
    val station = UserOrgEntityFingerprint.method.definingClass
    val isLinkRead = { instruction: Instruction ->
        instruction.opcode == Opcode.IGET_OBJECT &&
            ((instruction as ReferenceInstruction).reference as FieldReference).let {
                it.definingClass == station && it.type == "Ljava/lang/String;"
            }
    }
    val topBar = mutableListOf<Pair<String, Method>>()
    classDefForEach { classDef ->
        classDef.methods.forEach { method ->
            if (method.callsMethod("setVisibility") && method.callsMethod("setOnClickListener") &&
                method.implementation!!.instructions.any(isLinkRead) &&
                method.implementation!!.instructions.any {
                    it.opcode == Opcode.CHECK_CAST &&
                        ((it as ReferenceInstruction).reference as TypeReference).type == MATERIAL_BUTTON
                }
            ) {
                topBar += classDef.type to method
            }
        }
    }
    val (type, found) = topBar.singleOrNull()
        ?: throw PatchException("Top bar donate button: expected 1, found ${topBar.size}")
    mutableClassDefBy(type).methods.single {
        it.name == found.name && it.returnType == found.returnType &&
            it.parameterTypes.map { p -> p.toString() } == found.parameterTypes.map { p -> p.toString() }
    }.apply {
        val reads = implementation!!.instructions.toList().withIndex().filter { isLinkRead(it.value) }
        val read = reads.singleOrNull() ?: throw PatchException("Top bar donation link: expected 1, found ${reads.size}")
        replaceInstruction(read.index, "const/4 v${(read.value as TwoRegisterInstruction).registerA}, 0x0")
    }
}
