package semicoloncolonel.mobilestream.patches.walmart.lists

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.BytecodePatch
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.stringOption
import app.morphe.patcher.util.returnEarly
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.Instruction
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.FieldReference
import com.android.tools.smali.dexlib2.iface.reference.StringReference
import semicoloncolonel.mobilestream.patches.walmart.shared.Constants

// ─────────────────────────────────────────────────────────────────────────────
// Price check: a card on product pages that sums up the price table on the item's
// page at camelmart.com, CamelCamelCamel's Walmart site, and links to that page.
//
// Products open in ItemPageFragment, or in ItemBottomSheetDialogFragment after a
// barcode scan. Both keep their names, and their arguments hold the item ID that
// is also in Camelmart's links. The chart ranges are the site's own: a link with
// no tp value shows all of the history.
// ─────────────────────────────────────────────────────────────────────────────

private const val PRICE_CHECK = "Lsemicoloncolonel/mobilestream/extension/walmart/PriceCheck;"
private const val ALL = "all"

private val RANGES = mapOf(
    "1 month" to "1m",
    "3 months" to "3m",
    "6 months" to "6m",
    "1 year" to "1y",
    "All (default)" to ALL,
)

private class ItemViewCreatedFingerprint(screen: String) : Fingerprint(
    definingClass = "Lcom/walmart/glass/item/view/$screen;",
    name = "onViewCreated",
    returnType = "V",
    parameters = listOf("Landroid/view/View;", "Landroid/os/Bundle;"),
)

private val ItemPageFingerprint = ItemViewCreatedFingerprint("ItemPageFragment")
private val ItemSheetFingerprint = ItemViewCreatedFingerprint("ItemBottomSheetDialogFragment")

private fun Instruction.reference() = (this as? ReferenceInstruction)?.reference

// The product name block is bound again when another color or size is picked, and
// the fragment's arguments keep the first item. The binder's first parameter is the
// page's state, which holds the product that is shown.
private object NameBindFingerprint : Fingerprint(
    definingClass = "Lcom/walmart/glass/item/view/productName/ProductNameView;",
    returnType = "V",
    custom = { method, _ ->
        method.parameterTypes.size > 2 &&
            method.parameterTypes.first().startsWith("Lcom/walmart/glass/item/viewmodel/")
    },
)

private object ProductToStringFingerprint : Fingerprint(
    name = "toString",
    strings = listOf("Product(minimalProduct=", ", usItemId="),
)

private object ShownItemFingerprint : Fingerprint(
    definingClass = PRICE_CHECK,
    name = "shownItem",
    returnType = "Ljava/lang/String;",
    parameters = listOf("Ljava/lang/Object;"),
)

private object ShownProductFingerprint : Fingerprint(
    definingClass = PRICE_CHECK,
    name = "shownProduct",
    returnType = "Ljava/lang/Object;",
    parameters = listOf("Ljava/lang/Object;"),
)

private object PurchasedBadgeClassFingerprint : Fingerprint(
    definingClass = PRICE_CHECK,
    name = "purchasedBadge",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
)

private object BoughtOnFingerprint : Fingerprint(
    definingClass = PRICE_CHECK,
    name = "boughtOn",
    returnType = "Ljava/lang/String;",
    parameters = listOf("Ljava/lang/Object;"),
)

// Makes the badge for an item you bought before. It returns the badge's own class,
// whose only String field is the date.
private object PurchasedBadgeFingerprint : Fingerprint(
    name = "previouslyPurchasedBadge",
    custom = { _, classDef -> classDef.type.startsWith("Lcom/walmart/glass/item/domain/") },
)

private object RangeFingerprint : Fingerprint(
    definingClass = PRICE_CHECK,
    name = "range",
    returnType = "Ljava/lang/String;",
    parameters = listOf(),
)

@Suppress("unused")
val priceCheckPatch: BytecodePatch = bytecodePatch(
    name = "Price check",
    description = "Adds a card to product pages that says how the price compares with the item's price history on " +
        "camelmart.com. Camelmart sees which item you check, and only when you tap the card. The card also shows " +
        "your store's price, how many are available, and when you last bought the item, when Walmart sends them. " +
        "The prices you see are saved on your phone only.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMPATIBILITY)
    extendWith("extensions/extension.mpe")

    val range by stringOption(
        key = "range",
        default = ALL,
        values = RANGES,
        title = "Chart range",
        description = "How much price history Camelmart's chart shows. The lowest, highest, and average prices " +
            "always cover all of its history.",
        required = true,
    ) { it in RANGES.values }

    execute {
        RangeFingerprint.method.returnEarly(range?.takeIf { it != ALL } ?: "")

        val state = NameBindFingerprint.method.parameterTypes.first().toString()
        val product = ProductToStringFingerprint.classDef.type
        val reads = NameBindFingerprint.method.implementation!!.instructions
            .filter { it.opcode == Opcode.IGET_OBJECT }
            .mapNotNull { it.reference() as? FieldReference }
        val productField = reads.first { it.type == product }
        val holderField = reads.first { it.definingClass == state && it.type == productField.definingClass }
        val itemField = ProductToStringFingerprint.method.implementation!!.instructions
            .dropWhile { (it.reference() as? StringReference)?.string != ", usItemId=" }
            .first { it.opcode == Opcode.IGET_OBJECT }
            .reference() as FieldReference

        ShownProductFingerprint.method.addInstructions(
            0,
            """
                check-cast p0, $state
                iget-object p0, p0, $holderField
                iget-object p0, p0, $productField
                return-object p0
            """,
        )
        ShownItemFingerprint.method.addInstructions(
            0,
            """
                check-cast p0, $product
                iget-object p0, p0, $itemField
                return-object p0
            """,
        )
        // Without this badge, the card leaves out the date.
        PurchasedBadgeFingerprint.methodOrNull?.returnType?.toString()?.let { badge ->
            val date = classDefBy(badge).instanceFields.singleOrNull { it.type == "Ljava/lang/String;" } ?: return@let
            PurchasedBadgeClassFingerprint.method.returnEarly(badge.removeSurrounding("L", ";").replace('/', '.'))
            BoughtOnFingerprint.method.addInstructions(
                0,
                """
                    check-cast p0, $badge
                    iget-object p0, p0, $date
                    return-object p0
                """,
            )
        }
        NameBindFingerprint.method.addInstructions(
            0,
            "invoke-static/range { p0 .. p1 }, $PRICE_CHECK->productShown(Landroid/view/View;Ljava/lang/Object;)V",
        )

        for (screen in listOf(ItemPageFingerprint, ItemSheetFingerprint)) {
            screen.method.addInstructions(
                0,
                "invoke-static/range { p0 .. p1 }, $PRICE_CHECK->itemPage(Ljava/lang/Object;Landroid/view/View;)V",
            )
        }
    }
}
