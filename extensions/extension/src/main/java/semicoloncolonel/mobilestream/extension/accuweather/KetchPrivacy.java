package semicoloncolonel.mobilestream.extension.accuweather;

import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * AccuWeather: "Opt out of data sale & sharing". Ketch hands the app its
 * US Privacy string as JSON. The string's third character is the opt-out of
 * sale: Y means opted out.
 */
@SuppressWarnings("unused")
public final class KetchPrivacy {
    private static final Pattern US_PRIVACY = Pattern.compile("\"1([YN-])[YN-]([YN-])\"");

    private KetchPrivacy() {
    }

    public static String optOut(String json) {
        if (json == null) return null;
        Matcher matcher = US_PRIVACY.matcher(json);
        return matcher.replaceAll("\"1$1Y$2\"");
    }
}
