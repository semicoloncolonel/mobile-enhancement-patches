package semicoloncolonel.mobilestream.patches.espn.shared

import app.morphe.patcher.patch.PatchException
import app.morphe.patcher.patch.resourcePatch
import org.w3c.dom.Element
import semicoloncolonel.mobilestream.patches.universal.misc.spoofSignaturePatch

private const val AMAZON_AD_APP_NAME = "espnamazon"

// Every ESPN patch depends on this one, so it always runs and is not listed.
//
// ESPN's Amazon Appstore build shares the package name, version names, and
// version codes of the Google Play build, but has alerts compiled out. The
// certificate in Constants tells the two apart. This looks inside the file as
// well, for a tool that does not check certificates and for a re-signed copy.
//
// Spoof signature is needed for alerts: Firebase refuses to register a
// re-signed ESPN for push unless the app reports its original certificate.
internal val googlePlayBuildPatch = resourcePatch {
    dependsOn(spoofSignaturePatch)

    execute {
        document("res/values/strings.xml").use { document ->
            val strings = document.getElementsByTagName("string")
            val isAmazon = (0 until strings.length).any {
                val string = strings.item(it) as Element
                string.getAttribute("name") == "ad_app_name" && string.textContent == AMAZON_AD_APP_NAME
            }
            if (isAmazon) {
                throw PatchException(
                    "This is ESPN's Amazon Appstore build, which has alerts turned off. APKMirror's recent " +
                        "ESPN files are this build. Install ESPN from Google Play or Aurora Store, then patch " +
                        "it with \"Use installed app\".",
                )
            }
        }
    }
}
