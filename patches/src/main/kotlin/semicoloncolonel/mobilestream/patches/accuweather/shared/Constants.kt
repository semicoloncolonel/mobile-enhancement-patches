package semicoloncolonel.mobilestream.patches.accuweather.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "AccuWeather",
        packageName = "com.accuweather.android",
        description = "AccuWeather forecasts, radar, and severe weather alerts.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xF05514,
        targets = listOf(
            devTarget("21.2.3-1-rc", versionCode = 210203001),
            devTarget("21.2.1-1-rc", versionCode = 220201001),
        )
    )

    // The native libraries are in the ABI split, not in base.apk.
    internal val REQUIRE_NATIVE_LIBS = requireNativeLibsPatch("AccuWeather", "libdatastore_shared_counter.so")
}
