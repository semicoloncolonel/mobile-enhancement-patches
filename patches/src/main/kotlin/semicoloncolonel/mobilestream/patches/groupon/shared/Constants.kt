package semicoloncolonel.mobilestream.patches.groupon.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.AppTarget
import app.morphe.patcher.patch.Compatibility

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Groupon",
        packageName = "com.groupon",
        description = "The Groupon local deals, goods, and getaways app.",
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x53A318,
        targets = listOf(
            AppTarget("26.20.1", versionCode = 262001000),
        )
    )
}
