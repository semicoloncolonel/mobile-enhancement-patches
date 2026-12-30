package semicoloncolonel.mobilestream.patches.dealseek.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import app.morphe.patcher.patch.AppTarget
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget

object Constants {
    private const val NAME = "DealSeek"
    private const val PACKAGE_NAME = "com.dealseekorg.dealseek"
    private const val DESCRIPTION = "The DealSeek shopping-deals app. Needs the Pairip license-check patch to " +
        "run once re-signed."
    private const val ICON_COLOR = 0xFF6329

    private val COMMUNITY_TARGETS = listOf(
        devTarget("1.70.13", versionCode = 531),
        devTarget("1.71.0", versionCode = 532),
        devTarget("1.72.0", versionCode = 533),
    )

    /** The versions whose community switch and tab list were checked. */
    val COMMUNITY_COMPATIBILITY = Compatibility(
        name = NAME,
        packageName = PACKAGE_NAME,
        description = DESCRIPTION,
        apkFileType = ApkFileType.APKM,
        appIconColor = ICON_COLOR,
        targets = COMMUNITY_TARGETS,
    )

    val COMPATIBILITY = Compatibility(
        name = NAME,
        packageName = PACKAGE_NAME,
        description = DESCRIPTION,
        apkFileType = ApkFileType.APKM,
        appIconColor = ICON_COLOR,
        targets = listOf(
            AppTarget("1.65.0", versionCode = 518),
            AppTarget("1.66.17", versionCode = 522),
            AppTarget("1.67.0", versionCode = 523),
            AppTarget("1.68.6", versionCode = 525),
            AppTarget("1.69.1", versionCode = 527),
        ) + COMMUNITY_TARGETS + listOf(
            // No version code: predates the version code rule.
            AppTarget("1.64.0"),
        )
    )
}
