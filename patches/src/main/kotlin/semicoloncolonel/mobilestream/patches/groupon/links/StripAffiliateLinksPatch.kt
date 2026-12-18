package semicoloncolonel.mobilestream.patches.groupon.links

import semicoloncolonel.mobilestream.patches.groupon.shared.Constants
import semicoloncolonel.mobilestream.patches.shared.links.stripAffiliateLinksPatch

@Suppress("unused")
val stripAffiliateLinksPatch = stripAffiliateLinksPatch(
    Constants.COMPATIBILITY,
    description = "Opens each deal and merchant link without affiliate tags or click tracking, and cleans a deal " +
        "link before it is shared or copied.",
)
