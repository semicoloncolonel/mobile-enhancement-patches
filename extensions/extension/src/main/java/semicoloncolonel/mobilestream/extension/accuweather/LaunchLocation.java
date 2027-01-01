package semicoloncolonel.mobilestream.extension.accuweather;

import android.os.SystemClock;

/**
 * AccuWeather: "Faster launch". The home page waits for these two location
 * requests, one after the other, so they get less time while the app opens.
 */
@SuppressWarnings("unused")
public final class LaunchLocation {
    private static final long LAUNCH_MS = 10_000;
    private static final long PLAY_SERVICES_MS = 2_500;
    private static final long GPS_MS = 500;

    /** When the home screen was last created, or 0 in a background process. */
    private static volatile long openedAt;

    private LaunchLocation() {
    }

    public static void opened() {
        openedAt = SystemClock.elapsedRealtime();
    }

    public static long playServicesTimeout(long original) {
        return opening() ? Math.min(original, PLAY_SERVICES_MS) : original;
    }

    public static long gpsTimeout(long original) {
        return opening() ? Math.min(original, GPS_MS) : original;
    }

    private static boolean opening() {
        long opened = openedAt;
        return opened != 0 && SystemClock.elapsedRealtime() - opened < LAUNCH_MS;
    }
}
