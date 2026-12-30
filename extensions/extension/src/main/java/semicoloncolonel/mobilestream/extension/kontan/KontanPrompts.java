package semicoloncolonel.mobilestream.extension.kontan;

import android.util.Log;

import java.util.HashMap;
import java.util.Map;

/**
 * Kontan (Flutter), "Hide rating prompt". Turns off the app's rating prompt in
 * the Remote Config values on their way to the app's Dart code.
 *
 * The Firebase classes are not visible here at compile time, so the value is
 * built by reflection.
 */
@SuppressWarnings("unused")
public final class KontanPrompts {
    private static final String TAG = "MSP-KontanPrompts";
    private static final String RATING_SWITCH = "enable_in_app_review";
    /** FirebaseRemoteConfig.VALUE_SOURCE_REMOTE. */
    private static final int SOURCE_REMOTE = 2;

    private KontanPrompts() {
    }

    public static Map<Object, Object> hideRating(Map<Object, Object> values) {
        try {
            Object off = Class.forName("com.google.firebase.remoteconfig.internal.FirebaseRemoteConfigValueImpl")
                    .getConstructor(String.class, int.class)
                    .newInstance("false", SOURCE_REMOTE);
            Map<Object, Object> changed = new HashMap<>(values);
            changed.put(RATING_SWITCH, off);
            return changed;
        } catch (Throwable t) {
            Log.w(TAG, "hideRating failed", t);
            return values;
        }
    }
}
