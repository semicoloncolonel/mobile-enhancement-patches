package semicoloncolonel.mobilestream.extension.dealseek.links;

/**
 * DealSeek: "Price history link".
 *
 * The link on a deal page passes the retailer and the product's ID to
 * Linking.openURL, such as "AmazonB000000000" or "Walmart123456789". This turns
 * that into the address of the product's page on CamelCamelCamel, or on
 * Camelmart, its Walmart site. Every other URL passes through unchanged.
 */
@SuppressWarnings("unused")
public final class PriceHistoryLink {
    private PriceHistoryLink() {
    }

    public static String resolve(String url) {
        if (url == null) return null;
        if (url.matches("Amazon[A-Z0-9]{10}")) {
            return "https://camelcamelcamel.com/product/" + url.substring("Amazon".length());
        }
        if (url.matches("Walmart[0-9]+")) {
            return "https://camelmart.com/product/" + url.substring("Walmart".length());
        }
        return url;
    }
}
