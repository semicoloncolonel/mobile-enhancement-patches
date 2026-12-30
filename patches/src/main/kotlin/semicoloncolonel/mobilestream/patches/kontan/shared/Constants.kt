package semicoloncolonel.mobilestream.patches.kontan.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Kontan",
        packageName = "co.id.kontannews",
        description = "The Kontan business news app from Indonesia.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x00568C,
        targets = listOf(devTarget("1.5.3", versionCode = 418)),
    )
}

// Kontan is a Flutter app. The Flutter engine and the app's own code
// (libapp.so) are only in the ABI split, so base.apk alone cannot start.
internal val requireNativeLibs = requireNativeLibsPatch("Kontan", "libapp.so")
