package semicoloncolonel.mobilestream.patches.taimi.shared

import app.morphe.patcher.patch.ApkFileType
import app.morphe.patcher.patch.Compatibility
import semicoloncolonel.mobilestream.patches.shared.misc.devTarget
import semicoloncolonel.mobilestream.patches.shared.misc.requireNativeLibsPatch

object Constants {
    val COMPATIBILITY = Compatibility(
        name = "Taimi",
        packageName = "com.takimi.android",
        description = "The Taimi dating app for phones. Warning: the patched app is re-signed, " +
            "which Taimi's security checks can detect and which may get your account permanently " +
            "banned. Taimi checks the app and the phone on its servers, which has not been tested here, so " +
            "the risk is real and cannot be ruled out. Do not use an account you would mind losing.",
        // A React Native (Hermes) app whose native libraries are only in the
        // per-ABI split, so a base APK alone is refused (requireNativeLibs).
        apkFileType = ApkFileType.APKM,
        appIconColor = 0x000000,
        targets = listOf(
            devTarget("5.1.437", versionCode = 780),
        ),
    )
}

/** Every Taimi patch depends on this check. */
internal val requireNativeLibs = requireNativeLibsPatch("Taimi", "libreactnative.so")
