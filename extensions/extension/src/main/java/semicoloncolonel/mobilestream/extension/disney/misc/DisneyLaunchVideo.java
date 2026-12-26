package semicoloncolonel.mobilestream.extension.disney.misc;

import android.annotation.SuppressLint;
import android.app.Application;
import android.util.Log;

import java.io.File;
import java.lang.reflect.Constructor;
import java.util.Collections;
import java.util.List;

/**
 * Makes Disney+ play one chosen launch video all year.
 *
 * Disney's launch video schedule is replaced with a single entry that is always
 * current. The app then downloads, stores, and plays the video with its own code.
 */
@SuppressWarnings("unused")
public final class DisneyLaunchVideo {
    private static final String TAG = "MSP-DISNEY";
    private static final String ITEM = "com.bamtechmedia.dominguez.config.model.SplashConfigItem";
    private static final String ADDRESS =
            "https://appconfigs.disney-plus.net/dmgz/prod/android/videos/splash/";
    // The app stores each video here under the last part of its address.
    private static final String FOLDER = "splash-video";
    // January 1, 2100, in seconds.
    private static final long END = 4102444800L;

    private DisneyLaunchVideo() {
    }

    /** The file name of the chosen video. The patch overwrites this. */
    public static String fileName() {
        return "";
    }

    /** The schedule with only the chosen video in it, or the original one if that fails. */
    public static List<?> schedule(List<?> original) {
        try {
            for (Constructor<?> constructor : Class.forName(ITEM).getDeclaredConstructors()) {
                Class<?>[] types = constructor.getParameterTypes();
                // video, animation, start, end, countries, entitlements, 3D video
                if (types.length != 7 || types[0] != String.class || types[2] != types[3]) {
                    continue;
                }
                Constructor<?> instant = types[2].getDeclaredConstructor(long.class, int.class);
                return Collections.singletonList(constructor.newInstance(
                        ADDRESS + fileName(), "", instant.newInstance(0L, 0),
                        instant.newInstance(END, 0), null, null, null));
            }
            Log.w(TAG, "launch video: schedule entry not recognized");
        } catch (Throwable t) {
            Log.w(TAG, "launch video: schedule not replaced", t);
        }
        return original;
    }

    /** What to download and play in a launch mode. Phones use LOTTIE, which has no video of its own. */
    public static List<String> addresses(Enum<?> mode) {
        String name = mode == null ? "" : mode.name();
        return "VIDEO".equals(name) || "LOTTIE".equals(name)
                ? Collections.singletonList(ADDRESS + fileName())
                : Collections.<String>emptyList();
    }

    /** True once the chosen video is on the phone. Until then the normal animation plays. */
    @SuppressLint("PrivateApi")
    public static boolean isReady() {
        try {
            Application app = (Application) Class.forName("android.app.ActivityThread")
                    .getMethod("currentApplication").invoke(null);
            return app != null
                    && new File(new File(app.getFilesDir(), FOLDER), fileName()).length() > 0;
        } catch (Throwable t) {
            Log.w(TAG, "launch video: could not check for the video", t);
            return false;
        }
    }
}
