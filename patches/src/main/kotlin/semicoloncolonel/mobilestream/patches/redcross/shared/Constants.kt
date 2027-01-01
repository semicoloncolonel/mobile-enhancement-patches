package semicoloncolonel.mobilestream.patches.redcross.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val EMERGENCY = Compatibility(
        name = "Red Cross Emergency",
        packageName = "com.cube.arc.hzd",
        description = "Emergency: Severe Weather App, by the American Red Cross.",
        // The guides and the native libraries are in splits.
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xED1B2E,
        targets = listOf(devTarget("5.5.1", versionCode = 505100)),
    )

    // The native libraries are in the ABI split, not in base.apk.
    internal val REQUIRE_NATIVE_LIBS = requireNativeLibsPatch("Red Cross Emergency", "libsqlcipher.so")
}
