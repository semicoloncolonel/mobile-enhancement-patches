package semicoloncolonel.mobilestream.patches.citizen.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Citizen",
        packageName = "sp0n.citizen",
        description = "The Citizen local safety and alerts app.",
        // Mapbox, which draws the home map, and the other native libraries are only
        // in the per-ABI split, so a base APK alone is refused (requireNativeLibs).
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xFF3B30,
        targets = listOf(
            AppTarget("0.1323.0", versionCode = 1157),
        ),
    )
}

internal val requireNativeLibs = requireNativeLibsPatch("Citizen", "libmapbox-maps.so")
