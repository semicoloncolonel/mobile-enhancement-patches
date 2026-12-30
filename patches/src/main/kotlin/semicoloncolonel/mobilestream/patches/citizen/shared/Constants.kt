package semicoloncolonel.mobilestream.patches.citizen.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Citizen",
        packageName = "sp0n.citizen",
        description = "The Citizen local safety and alerts app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xFF3B30,
        targets = listOf(
            AppTarget("0.1323.0", versionCode = 1157),
        ),
    )
}
