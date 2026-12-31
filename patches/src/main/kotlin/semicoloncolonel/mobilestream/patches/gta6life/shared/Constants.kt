package semicoloncolonel.mobilestream.patches.gta6life.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "GTA 6 Life",
        packageName = "com.ariasolutions.gta6life",
        description = "Life: Map & Cheats for GTA 6, an unofficial companion app with a map, guides, and cheat codes.",
        // A React Native (Hermes) app whose native libraries are only in the
        // per-ABI split, so a base APK alone is refused (requireNativeLibs).
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x1D002E,
        targets = listOf(devTarget("1.2.19", versionCode = 47)),
    )
}

/** Every GTA 6 Life patch depends on this check. */
internal val requireNativeLibs = requireNativeLibsPatch("GTA 6 Life", "libreactnative.so")
