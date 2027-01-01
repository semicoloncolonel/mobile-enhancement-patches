package semicoloncolonel.mobilestream.patches.accuweather.misc

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.extensions.InstructionExtensions.instructionsOrNull
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.util.proxy.mutableTypes.MutableMethod
import com.android.tools.smali.dexlib2.AccessFlags
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.builder.BuilderTryBlock
import com.android.tools.smali.dexlib2.builder.MutableMethodImplementation
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import semicoloncolonel.mobilestream.patches.accuweather.shared.Constants
import java.lang.reflect.Field
import java.lang.reflect.ParameterizedType

// AccuWeather 21.2.3. The app builds a set of active SKUs from the storefront
// response and Play Billing, then feature gates check that set for PREMIUM_PLUS.
// This forces the set that the gates see to contain PREMIUM_PLUS, and clears the
// storefront set so no mismatch dialog appears. Server-side content may still
// be withheld.

private fun MutableMethod.ensureRegisters(needed: Int) {
    val impl = implementation ?: return
    if (impl.registerCount >= needed) return
    val field = MutableMethodImplementation::class.java.declaredFields
        .firstOrNull { it.type == Int::class.javaPrimitiveType }
        ?.apply { isAccessible = true }
        ?: return
    field.setInt(impl, needed)
}

private fun MutableMethod.clearBody() {
    val impl = implementation ?: return
    val field = MutableMethodImplementation::class.java.declaredFields
        .firstOrNull { f ->
            if (!List::class.java.isAssignableFrom(f.type)) return@firstOrNull false
            val generic = f.genericType as? ParameterizedType ?: return@firstOrNull false
            val arg = generic.actualTypeArguments.firstOrNull() ?: return@firstOrNull false
            arg.typeName.startsWith(BuilderTryBlock::class.java.name)
        }
        ?.apply { isAccessible = true }
        ?: return
    @Suppress("UNCHECKED_CAST")
    (field.get(impl) as MutableList<*>).clear()
    val n = impl.instructions.toList().size
    repeat(n) { impl.removeInstruction(0) }
}

@Suppress("unused")
val unlockPremiumPlusPatch = bytecodePatch(
    name = "Unlock Premium+",
    description = "Experimental. Forces the local subscription set to contain Premium+ so feature gates pass. Server-side content may still be withheld.",
    default = false,
) {
    category("Misc")
    compatibleWith(Constants.COMPATIBILITY)

    execute {
        val subFlowClass = classDefByStrings("loginManager")
            .intersect(classDefByStrings("Bearer ").toSet())
            .intersect(classDefByStrings("uploadSubscriptionsToStorefrontUseCase").toSet())
            .firstOrNull()
            ?: throw PatchException("AccuWeather: subscription flow class not found")

        val buildSubSet = mutableClassDefBy(subFlowClass).methods
            .firstOrNull { m ->
                AccessFlags.PRIVATE.isSet(m.accessFlags) &&
                    !AccessFlags.STATIC.isSet(m.accessFlags) &&
                    m.returnType == "Ljava/util/Set;" &&
                    m.parameterTypes.size == 1 &&
                    m.parameterTypes[0] == "Ljava/util/List;"
            }
            ?: throw PatchException("AccuWeather: buildSubscriptionSet not found")

        val skuClass = classDefByStrings("ActiveSubscription(userEntitlement=").firstOrNull()
            ?: throw PatchException("AccuWeather: SKU class not found")
        val skuType = skuClass.type

        val skuCtor = skuClass.methods.firstOrNull { m ->
            m.name == "<init>" && m.parameterTypes.size == 2 && m.parameterTypes[1] == "Ljava/lang/String;"
        } ?: throw PatchException("AccuWeather: SKU constructor not found")
        val tierEnumType = skuCtor.parameterTypes[0].toString()

        val tierClinit = mutableClassDefBy(tierEnumType).methods.firstOrNull { it.name == "<clinit>" }
            ?: throw PatchException("AccuWeather: tier enum clinit not found")
        val clinit = tierClinit.instructionsOrNull?.toList()
            ?: throw PatchException("AccuWeather: tier enum clinit empty")

        val ppIdx = clinit.indexOfFirst { instr ->
            ((instr as? ReferenceInstruction)?.reference as? StringReference)?.string == "PREMIUM_PLUS"
        }
        if (ppIdx < 0) throw PatchException("AccuWeather: PREMIUM_PLUS string not found")

        val premiumPlusField = clinit.drop(ppIdx + 1).take(6)
            .firstOrNull { instr ->
                instr.opcode == Opcode.SPUT_OBJECT &&
                    ((instr as? ReferenceInstruction)?.reference as? FieldReference)?.type == tierEnumType
            }
            ?.let { (it as? ReferenceInstruction)?.reference as? FieldReference }
            ?: throw PatchException("AccuWeather: PREMIUM_PLUS field not found")

        val premiumPlusSmali = "sget-object v1, ${premiumPlusField.definingClass}->${premiumPlusField.name}:${premiumPlusField.type}"
        val skuCtorDesc = "$skuType-><init>($tierEnumType Ljava/lang/String;)V"

        buildSubSet.clearBody()
        buildSubSet.ensureRegisters(2)
        buildSubSet.addInstructions(0, """
            invoke-static {}, Ljava/util/Collections;->emptySet()Ljava/util/Set;
            move-result-object v0
            return-object v0
        """)

        val successClass = classDefByStrings("Success(active=").firstOrNull()
            ?: throw PatchException("AccuWeather: Success class not found")
        val successGetSet = mutableClassDefBy(successClass).methods
            .firstOrNull { m ->
                !AccessFlags.STATIC.isSet(m.accessFlags) &&
                    m.returnType == "Ljava/util/Set;" &&
                    m.parameterTypes.isEmpty()
            }
            ?: throw PatchException("AccuWeather: getActiveSet not found")

        successGetSet.clearBody()
        successGetSet.ensureRegisters(5)
        successGetSet.addInstructions(0, """
            new-instance v0, $skuType
            $premiumPlusSmali
            const-string v2, ""
            invoke-direct {v0, v1, v2}, $skuCtorDesc
            invoke-static {v0}, Ljava/util/Collections;->singleton(Ljava/lang/Object;)Ljava/util/Set;
            move-result-object v0
            return-object v0
        """)
    }
}
