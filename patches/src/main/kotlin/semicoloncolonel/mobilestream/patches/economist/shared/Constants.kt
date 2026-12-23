package semicoloncolonel.mobilestream.patches.economist.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "The Economist",
        packageName = "com.economist.lamarr",
        description = "The Economist news app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0xE3120B,
        targets = listOf(
            AppTarget("4.114.0", versionCode = 4841951),
            AppTarget("4.116.0", versionCode = 4854321),
            AppTarget("4.118.0", versionCode = 4876510),
        )
    )
}
