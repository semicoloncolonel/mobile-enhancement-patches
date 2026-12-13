package semicoloncolonel.mobilestream.patches.walmart.misc

import app.morphe.patcher.Fingerprint
import app.morphe.patcher.patch.bytecodePatch
import com.android.tools.smali.dexlib2.Opcode
import com.android.tools.smali.dexlib2.iface.instruction.ReferenceInstruction
import com.android.tools.smali.dexlib2.iface.reference.TypeReference
import semicoloncolonel.mobilestream.patches.shared.misc.isOptionOn
import semicoloncolonel.mobilestream.patches.walmart.shared.insertBeforeEachReturn

// ─────────────────────────────────────────────────────────────────────────────
// List deals banner.
//
// Adapted from Mlkem's Walmart Canada "Promotion Cleanup" (GPL-3.0):
// https://github.com/Mlkem/Morphe/blob/f12eeb8/patches/src/main/kotlin/app/canada/patches/CanadaPatches.kt
// Changed for Walmart US: the Canada pack hooks ListDealsBottomBanner's
// setters, but Walmart US never creates that view. In Walmart US the banner is
// a list row, ListItem.DealsBottomBanner, bound by an adapter delegate inside
// ListsDetailRecyclerView. The delegate is found by the check-cast to that row
// type, and its view holder is collapsed after it binds. The banner links to
// Walmart's deals pages. The deals on the list's own items are not touched.
// ─────────────────────────────────────────────────────────────────────────────

private const val DEALS_BANNER_ROW = "Lcom/walmart/glass/lists/domain/ListItem\$DealsBottomBanner;"

// onBindViewHolder(items, position, holder, payloads): the one in a
// ListsDetailRecyclerView inner class that casts its item to DealsBottomBanner.
internal object DealsBannerBindFingerprint : Fingerprint(
    returnType = "V",
    custom = { method, classDef ->
        classDef.type.startsWith("Lcom/walmart/glass/lists/view/lists/ListsDetailRecyclerView\$") &&
            method.parameterTypes.size == 4 &&
            method.parameterTypes[1].toString() == "I" &&
            method.implementation?.instructions?.any {
                it.opcode == Opcode.CHECK_CAST &&
                    ((it as ReferenceInstruction).reference as TypeReference).type == DEALS_BANNER_ROW
            } == true
    },
)

// Part of hidePromptsAndPopupsPatch: runs only when its "dealsBanner" option is on.
internal val hideListDealsBannerPatch = bytecodePatch {
    extendWith("extensions/extension.mpe")

    execute {
        if (!isOptionOn(hidePromptsAndPopupsPatch, "dealsBanner")) return@execute
        DealsBannerBindFingerprint.method.insertBeforeEachReturn(
            "invoke-static/range { p3 .. p3 }, " +
                "Lsemicoloncolonel/mobilestream/extension/walmart/ListDealsBanner;->hide(Ljava/lang/Object;)V",
        )
    }
}
