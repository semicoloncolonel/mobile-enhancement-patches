package semicoloncolonel.mobilestream.patches.dealseek.links

import app.morphe.patcher.extensions.InstructionExtensions.addInstructions
import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.bytecodePatch
import app.morphe.patcher.patch.rawResourcePatch
import semicoloncolonel.mobilestream.patches.dealseek.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.misc.HERMES_BUNDLE
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle
import semicoloncolonel.mobilestream.patches.shared.misc.disableExpoUpdatesPatch

private const val PRICE_HISTORY_LINK =
    "Lsemicoloncolonel/mobilestream/extension/dealseek/links/PriceHistoryLink;"

// ─────────────────────────────────────────────────────────────────────────────
// DealSeek 1.72.0: Price history link.
//
// Below the button that opens the store, a deal page shows CommissionsDisclaimer,
// the note about affiliate commissions with a "Read more" link. On Amazon and
// Walmart deals it now starts with one more link, "Price history".
//
//   The deal page     passed the component {isAmazon: <retailer> === "Amazon"}.
//                     It now passes {deal: <deal>, collectionSlug: <retailer>},
//                     an object shape the same function already builds.
//   The component     spends over half of its bytecode remembering its last
//                     output. It is rewritten without that, which leaves room
//                     for the link. The note itself reads and works as before.
//   The link          calls Linking.openURL with the retailer and the product's
//                     ID, such as "AmazonB000000000", and PriceHistoryLink
//                     (extension) turns that into the address.
//
// The bundle has no string "Price history", so the label takes the place of the
// source text of a worklet in Reanimated's performance monitor, a developer
// overlay that the app does not include in any screen.
// ─────────────────────────────────────────────────────────────────────────────

private const val COMPONENT = "CommissionsDisclaimer"

private const val UNUSED_TEXT = "(function getFps_reactNativeReanimated_PerformanceMonitorTsx2(renderTimeInMs)" +
    "{return 1000/renderTimeInMs;})"

/** Builds Hermes version 98 bytecode, with the opcodes this patch needs. */
private class Code(private val bundle: HermesBundle) {
    private val out = ArrayList<Byte>()
    private val jumps = mutableListOf<Pair<Int, String>>()
    private val labels = mutableMapOf<String, Int>()

    fun raw(vararg values: Int) = apply { values.forEach { out += it.toByte() } }
    fun raw(values: ByteArray) = apply { out += values.toList() }

    fun param(r: Int, index: Int) = raw(0x89, r, index)
    fun undefined(r: Int) = raw(0x93, r)
    fun nul(r: Int) = raw(0x94, r)
    fun parentEnvironment(r: Int) = raw(0x34, r, 0)
    fun environment(r: Int, env: Int, slot: Int) = raw(0x3B, r, env, slot)
    fun index(r: Int, array: Int, i: Int) = raw(0x5E, r, array, i)
    fun strictEquals(r: Int, a: Int, b: Int) = raw(0x17, r, a, b)
    fun add(r: Int, a: Int, b: Int) = raw(0x1E, r, a, b)

    /** Call1 is 6C, Call2 is 6E, and Call3 is 6F. The first of [args] is "this". */
    fun call(r: Int, f: Int, vararg args: Int) = raw(intArrayOf(0x6C, 0x6E, 0x6F)[args.size - 1], r, f, *args)
    fun put(o: Int, value: Int, slot: Int) = raw(0x52, o, value, slot)
    fun array(r: Int, size: Int) = raw(0x08, r, size, 0)
    fun element(array: Int, value: Int, i: Int) = raw(0x5A, array, value, i)
    fun ret(r: Int) = raw(0x76, r)

    fun string(r: Int, text: String) = string(r, bundle.stringId(text))
    fun string(r: Int, id: Int) =
        if (id <= 0xFFFF) raw(0x90, r, id and 0xFF, id ushr 8)
        else raw(0x91, r, id and 0xFF, (id ushr 8) and 0xFF, (id ushr 16) and 0xFF, id ushr 24)

    /** [cache] is the property's slot in the function's cache: one slot per property. */
    fun get(r: Int, o: Int, cache: Int, property: String) = apply {
        val id = bundle.stringId(property)
        when {
            id <= 0xFF -> raw(0x44, r, o, cache, id)
            id <= 0xFFFF -> raw(0x45, r, o, cache, id and 0xFF, id ushr 8)
            else -> throw PatchException("Hermes property \"$property\" has a long id")
        }
    }

    fun ifTrue(r: Int, label: String) = jump(0xB0, r, label)
    fun ifFalse(r: Int, label: String) = jump(0xB2, r, label)
    private fun jump(opcode: Int, r: Int, label: String) = apply {
        jumps += out.size to label
        raw(opcode, 0, r)
    }
    fun label(name: String) = apply { labels[name] = out.size }

    fun build(): ByteArray {
        val code = out.toByteArray()
        for ((at, label) in jumps) {
            val distance = labels.getValue(label) - at
            check(distance in 0..127) { "Jump to $label is too long" }
            code[at + 1] = distance.toByte()
        }
        return code
    }
}

/** The first place in this code that matches [pattern], where -1 is any byte. */
private fun ByteArray.find(what: String, vararg pattern: Int): Int {
    val hits = (0..size - pattern.size).filter { at ->
        pattern.indices.all { pattern[it] < 0 || this[at + it] == pattern[it].toByte() }
    }
    return hits.singleOrNull() ?: throw PatchException("$what: expected 1, found ${hits.size}")
}

private fun low(id: Int) = id and 0xFF
private fun high(id: Int) = (id ushr 8) and 0xFF

/** Passes the deal and its retailer to the component in place of isAmazon. */
private fun HermesBundle.passDeal() {
    val using = listOf(COMPONENT, "OtherBuyingOptions", "PurchaseCheckPrompt")
    val code = code("renderCTASection", using)

    // GetById "OtherBuyingOptions", then NewObjectWithBufferLong
    // {deal, collectionSlug, onExternalClick}; PutOwnBySlotIdx r10 (the deal), 0.
    val other = stringId("OtherBuyingOptions")
    val shape = code.find(
        "Shape with the deal",
        0x45, 8, 2, -1, low(other), high(other), 0x02, 2, -1, -1, -1, -1, -1, -1, -1, -1, 0x52, 2, 0x0A, 0,
    ) + 8

    // GetById "CommissionsDisclaimer", then {isAmazon: getRetailerName(r10) === "Amazon"}.
    val component = stringId(COMPONENT)
    val start = code.find("Commission note", 0x45, 7, 6, -1, low(component), high(component)) + 6
    val end = code.find("Commission note props", 0x52, 6, 1, 0, 0x6F, 6, 8, 0, 7, 6) + 4
    val retailer = stringId("getRetailerName")
    val part = code.copyOfRange(start, end)
    val lookup = part.find(
        "Retailer name",
        0x5E, 9, 9, -1, 0x6E, 9, 0x0B, 0, 9, 0x45, 9, 9, -1, low(retailer), high(retailer), 0x6E, 0x0A, 9, 0, 0x0A,
    )
    val new = Code(this)
        .raw(0x02, 6).raw(code.copyOfRange(shape, shape + 8))
        .put(6, 10, 0)
        .raw(part.copyOfRange(lookup, lookup + 15))
        .call(9, 9, 0, 10)
        .put(6, 9, 1)
        .build()
    val spare = part.size - new.size
    if (spare < 0 || spare % 2 != 0) throw PatchException("Commission note props: $spare bytes left")
    // LoadConstUndefined r9 fills what is left: r9 is not read again.
    writeCode("renderCTASection", using, start, new + ByteArray(spare) { if (it % 2 == 0) 0x93.toByte() else 9 })
}

/** The component without its memory of the last output, and with the new link. */
private fun HermesBundle.addLink(label: Int) {
    val using = listOf("paidLink", "readMore")
    val old = code(COMPONENT, using)

    // The slots the original reads, so that a changed module fails the patch.
    old.find("Module", 0x34, 0x0B, 0, 0x3B, 9, 0x0B, 0, 0x3B, 4, 0x0B, 1, 0x5E, 3, 4, 4, 0x93, 1)
    old.find("Translations", 0x5E, 6, 4, 5, 0x6E, 6, 9, 1, 6)
    old.find("Marketplace", 0x5E, 7, 4, 3, 0x6E, 7, 9, 1, 7)
    old.find("Text", 0x3B, 3, 0x0B, 3, 0x44, 0x0E, 3, 9, -1, 0x5E, 3, 4, 6)
    old.find("Link handler", 0x3B, 0x0F, 0x0B, 4, 0x52, 3, 0x0F, 2)
    code("_temp", listOf("https://dealseek.com/affiliate-disclosure"))
        .find("Linking", 0x34, 0, 0, 0x3B, 0, 0, 2, 0x45, 2, 0, 0, low(stringId("Linking")), high(stringId("Linking")))

    // {style, size: "xs", onPress, children} and {style, size: "xs", children}.
    val linkShape = old.find("Link props", 0x02, 3, -1, -1, -1, -1, -1, -1, -1, -1, 0x3B, 0x0F, 0x0B, 5) + 2
    val noteShape = old.find("Note props", 0x02, 4, -1, -1, -1, -1, -1, -1, -1, -1, 0x3B, 0x0B, 0x0B, 5) + 2
    fun Code.linkProps(r: Int) = raw(0x02, r).raw(old.copyOfRange(linkShape, linkShape + 8)).put(r, 15, 0)
    fun Code.noteProps(r: Int) = raw(0x02, r).raw(old.copyOfRange(noteShape, noteShape + 8))

    val new = Code(this)
        .parentEnvironment(11)
        .environment(9, 11, 0) // the module loader
        .environment(4, 11, 1) // the module's dependencies
        .undefined(1)
        // r3: the deal. r2: whether it is Amazon's.
        .param(2, 1)
        .get(3, 2, 0, "deal")
        .get(2, 2, 1, "collectionSlug")
        .string(5, "Amazon")
        .strictEquals(2, 2, 5)
        // r6: the translate function.
        .index(6, 4, 5).call(6, 9, 1, 6)
        .get(7, 6, 2, "useTranslations")
        .string(6, "components.deals.productDetailContent.legal")
        .call(6, 7, 1, 6)
        // No commissions in this country: nothing to show.
        .index(7, 4, 3).call(7, 9, 1, 7)
        .get(7, 7, 3, "useMarketplaceCapabilities")
        .call(7, 7, 1)
        .get(8, 7, 4, "affiliate")
        .get(8, 8, 6, "android")
        .ifTrue(8, "show")
        .nul(0).ret(0)
        .label("show")
        // r14: jsx. r13: AppText. r15: the link style.
        .environment(14, 11, 3).get(14, 14, 9, "jsx")
        .index(13, 4, 6).call(13, 9, 1, 13).get(13, 13, 10, "AppText")
        .environment(15, 11, 5).get(15, 15, 11, "link")
        // r7: the "Read more" link.
        .string(10, "readMore").call(10, 6, 1, 10)
        .linkProps(7)
        .environment(12, 11, 4).put(7, 12, 2)
        .put(7, 10, 3)
        .call(7, 14, 1, 13, 7)
        // r8: the "Price history" link, and r12: the line break after it.
        .nul(8).nul(12)
        .param(5, 1).get(5, 5, 1, "collectionSlug")
        .ifTrue(2, "linked")
        .string(10, "Walmart").strictEquals(10, 5, 10)
        .ifFalse(10, "note")
        .label("linked")
        .get(10, 3, 5, "asin")
        .ifFalse(10, "note")
        .add(10, 5, 10) // "Amazon" or "Walmart", then the ID
        .environment(5, 11, 2).get(5, 5, 7, "Linking")
        .get(0, 5, 8, "openURL")
        .get(12, 0, 12, "bind")
        .call(0, 12, 0, 5, 10) // openURL.bind(Linking, retailer + ID)
        .linkProps(8)
        .put(8, 0, 2)
        .string(10, label).put(8, 10, 3)
        .call(8, 14, 1, 13, 8)
        .string(12, "\n")
        .label("note")
        .string(5, "paidLink").call(5, 6, 1, 5)
        .string(10, "commissionsDisclaimer")
        .ifFalse(2, "text")
        .string(10, "amazonCommissionsDisclaimer")
        .label("text")
        .call(10, 6, 1, 10)
        .string(3, " ")
        .noteProps(0)
        .environment(2, 11, 5).get(2, 2, 13, "note").put(0, 2, 0)
        .array(2, 7)
        .element(2, 8, 0).element(2, 12, 1)
        .element(2, 5, 2).element(2, 3, 3).element(2, 10, 4)
        .element(2, 3, 5).element(2, 7, 6)
        .put(0, 2, 2)
        .call(2, 14, 1, 13, 0)
        .ret(2)
        .build()
    writeCode(COMPONENT, using, 0, new)
}

private val addPriceHistoryLinkPatch = rawResourcePatch {
    execute {
        val file = get(HERMES_BUNDLE)
        val bundle = HermesBundle(file.readBytes())
        val label = bundle.reuseString(UNUSED_TEXT, "Price history")
        bundle.passDeal()
        bundle.addLink(label)
        file.writeBytes(bundle.toByteArray())
    }
}

@Suppress("unused")
val priceHistoryLinkPatch = bytecodePatch(
    name = "Price history link",
    description = "Adds a link on Amazon and Walmart deals that opens the product's price history on CamelCamelCamel " +
        "or Camelmart.",
    default = false,
) {
    category("Interface")
    compatibleWith(Constants.COMMUNITY_COMPATIBILITY)

    dependsOn(addPriceHistoryLinkPatch, disableExpoUpdatesPatch)
    extendWith("extensions/extension.mpe")

    execute {
        OpenUrlFingerprint.method.addInstructions(
            0,
            """
                invoke-static/range { p1 .. p1 }, $PRICE_HISTORY_LINK->resolve(Ljava/lang/String;)Ljava/lang/String;
                move-result-object p1
            """.trimIndent(),
        )
    }
}
