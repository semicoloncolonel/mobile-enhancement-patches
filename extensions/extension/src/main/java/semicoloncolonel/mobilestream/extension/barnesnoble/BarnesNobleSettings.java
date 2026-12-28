package semicoloncolonel.mobilestream.extension.barnesnoble;

import android.content.res.Configuration;
import android.content.res.Resources;
import android.os.Build;
import android.util.Log;
import android.webkit.WebView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Iterator;
import java.util.Locale;

/**
 * Barnes & Noble (258): changes to the settings file the app downloads, which
 * lists its tabs and colors, and to the messages it sends to its web pages.
 *
 * Every switch is off until a patch overwrites it to return true. The app
 * keeps its own copy of the settings file unchanged: only what the app reads
 * is edited, so a color or tab comes back when a patch is left out.
 */
@SuppressWarnings("unused")
public final class BarnesNobleSettings {
    private static final String TAG = "MSP-BN";

    private BarnesNobleSettings() {
    }

    /** Overwritten to return true by "Hide Membership tab". */
    public static boolean hideMembershipTab() {
        return false;
    }

    /** Overwritten to return true by "Dark mode". */
    public static boolean darkMode() {
        return false;
    }

    /** Overwritten to return true by "Disable forced updates". */
    public static boolean ignoreMinimumVersion() {
        return false;
    }

    /** Android 13 is the first version that darkens the pages of an app like this one. */
    static boolean canDarken() {
        return darkMode() && Build.VERSION.SDK_INT >= 33;
    }

    private static boolean isNight() {
        int mode = Resources.getSystem().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK;
        return mode == Configuration.UI_MODE_NIGHT_YES;
    }

    /** Called for each text the settings module returns to JavaScript. */
    public static String filterResult(String key, String value) {
        return "json".equals(key) ? filterSettings(value) : value;
    }

    /** Called for the saved settings the app starts with. */
    public static String filterSettings(String json) {
        boolean dark = canDarken() && isNight();
        if (json == null || json.isEmpty() || !(dark || hideMembershipTab())) return json;
        try {
            JSONObject settings = new JSONObject(json);
            JSONObject config = settings.optJSONObject("config");
            JSONObject navigation = config == null ? null : config.optJSONObject("navigation");
            if (hideMembershipTab() && navigation != null) {
                JSONArray items = navigation.optJSONArray("items");
                for (int i = items == null ? -1 : items.length() - 1; i >= 0; i--) {
                    JSONObject item = items.optJSONObject(i);
                    if (item != null && "Membership".equalsIgnoreCase(item.optString("title"))) items.remove(i);
                }
            }
            if (dark) {
                darken(settings.optJSONObject("theme"));
                if (config != null) darken(config.optJSONObject("header"));
                darken(navigation);
                // Most screens have a top bar of their own.
                JSONObject screens = settings.optJSONObject("screens");
                for (Iterator<String> ids = screens == null ? null : screens.keys(); ids != null && ids.hasNext(); ) {
                    JSONObject screen = screens.optJSONObject(ids.next());
                    if (screen != null) darken(screen.optJSONObject("header"));
                }
            }
            return settings.toString();
        } catch (Throwable t) {
            Log.w(TAG, "could not change the app's settings", t);
            return json;
        }
    }

    private static void darken(Object node) throws Exception {
        if (node instanceof JSONArray) {
            JSONArray array = (JSONArray) node;
            for (int i = 0; i < array.length(); i++) darken(array.opt(i));
        } else if (node instanceof JSONObject) {
            JSONObject object = (JSONObject) node;
            for (Iterator<String> keys = object.keys(); keys.hasNext(); ) {
                String key = keys.next();
                Object value = object.opt(key);
                // White text on a blue button or badge is readable in the dark.
                if (key.equals("badge") || key.startsWith("button_primary")) continue;
                if (value instanceof String) object.put(key, darkColor((String) value));
                else darken(value);
            }
            // The logo is a picture with dark letters, so it keeps a light background.
            JSONObject image = object.optJSONObject("image");
            JSONObject style = object.optJSONObject("style");
            if (image != null && style != null && "image".equals(image.optString("type"))) {
                style.put("backgroundColor", "#e6e6e6ff").put("borderRadius", 4);
            }
        }
    }

    /** White becomes near-black, dark gray near-white, and dark blue light blue. Other text is returned as it is. */
    static String darkColor(String color) {
        if (!color.matches("#[0-9a-fA-F]{6}([0-9a-fA-F]{2})?")) return color;
        int red = Integer.parseInt(color.substring(1, 3), 16);
        int green = Integer.parseInt(color.substring(3, 5), 16);
        int blue = Integer.parseInt(color.substring(5, 7), 16);
        int high = Math.max(red, Math.max(green, blue));
        int low = Math.min(red, Math.min(green, blue));
        String alpha = color.substring(7);
        if (high - low > 40) {
            // A color: only one too dark to see on black is lightened, halfway to white.
            if ((red * 299 + green * 587 + blue * 114) / 1000 > 110) return color;
            return hex((red + 255) / 2, (green + 255) / 2, (blue + 255) / 2) + alpha;
        }
        int gray = 18 + (255 - (high + low) / 2) * 217 / 255;
        return hex(gray, gray, gray) + alpha;
    }

    private static String hex(int red, int green, int blue) {
        return String.format(Locale.ROOT, "#%02x%02x%02x", red, green, blue);
    }

    /** Called for every script the app runs in a web page. Page layouts arrive this way. */
    public static String filterScript(String script) {
        try {
            if (!ignoreMinimumVersion() || script == null || !script.contains("minimumVersion")) return script;
            // The update check does nothing when no minimum version is set.
            String changed = script.replaceAll("(minimumVersion\\\\*\":\\\\*\")[0-9.]+", "$1");
            if (!changed.equals(script)) Log.i(TAG, "cleared the minimum app version");
            return changed;
        } catch (Throwable t) {
            return script;
        }
    }

    /** Called when a web view is created. Android darkens its pages while the app's theme is dark. */
    public static void onWebViewCreated(WebView view) {
        try {
            if (!canDarken()) return;
            view.getSettings().setAlgorithmicDarkeningAllowed(true);
            if (isNight()) view.setBackgroundColor(0xFF121212);
        } catch (Throwable t) {
            Log.w(TAG, "could not darken a page", t);
        }
    }
}
