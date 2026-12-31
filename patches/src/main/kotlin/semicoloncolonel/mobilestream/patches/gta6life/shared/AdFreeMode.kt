package semicoloncolonel.mobilestream.patches.gta6life.shared

import app.morphe.patcher.patch.PatchException
import semicoloncolonel.mobilestream.patches.shared.misc.HermesBundle

private const val AD_CUT = "adsCutReason"
private const val RETURN_SIZE = 6

/**
 * Makes adsCutReason answer "country" at once, as it does in the countries
 * where the app shows no ads. The function ends with
 *
 *   LoadConstString  r1, "country"    90 01 <id u16>
 *   Ret              r1               76 01
 *
 * and those six bytes are copied to its start. Bytecode version 99.
 */
internal fun HermesBundle.turnOnAdFreeMode() {
    if (version != 99) throw PatchException("Expected Hermes bytecode version 99, found $version")
    val using = listOf("country", "connection")
    val country = stringId("country")
    val answer = code(AD_CUT, using).takeLast(RETURN_SIZE).toByteArray()
    val expected = byteArrayOf(
        0x90.toByte(), 1, (country and 0xFF).toByte(), (country ushr 8).toByte(),
        0x76, 1,
    )
    if (!answer.contentEquals(expected)) throw PatchException("GTA 6 Life's ad-free country check has changed")
    writeCode(AD_CUT, using, 0, answer)
}
