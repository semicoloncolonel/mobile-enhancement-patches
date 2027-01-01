package semicoloncolonel.mobilestream.extension.redcross;

import android.content.Context;
import android.location.Address;
import android.location.Geocoder;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.regex.Pattern;

/**
 * Red Cross Emergency: "Fix location search". Answers the app's place searches
 * with Android's own geocoder in place of Google Places.
 *
 * <p>The app calls these from a coroutine on its main thread. The work is done
 * on another thread, and the coroutine is resumed on the main thread.
 */
@SuppressWarnings("unused")
public final class LocationSearch {
    private static final String TAG = "MSP-PLACES";
    /** The same places the app's own search is limited to. */
    private static final Set<String> COUNTRIES =
            new HashSet<>(Arrays.asList("US", "PR", "VI", "AS", "MP", "GU"));
    private static final Pattern ZIP = Pattern.compile("\\d{5}");
    private static final int MAX_RESULTS = 5;
    private static final String SEPARATOR = "\u001f";

    private static final ExecutorService WORKER = Executors.newCachedThreadPool();
    private static final Handler MAIN = new Handler(Looper.getMainLooper());
    private static final AtomicInteger TYPED = new AtomicInteger();

    private LocationSearch() {
    }

    /** The search box changed, so an answer to an earlier search is out of date. */
    public static void typed() {
        TYPED.incrementAndGet();
    }

    /** Resumes the coroutine with a list of the app's own search results. */
    public static void search(Context context, String query, Object continuation, Class<?> resultClass) {
        int search = TYPED.get();
        WORKER.execute(() -> {
            List<Object> results = new ArrayList<>();
            try {
                for (Address address : find(context, query.trim())) {
                    results.add(result(address, query.trim(), resultClass));
                }
            } catch (Exception ex) {
                Log.w(TAG, "search failed: " + ex.getClass().getSimpleName());
            }
            MAIN.post(() -> {
                if (search == TYPED.get()) resume(continuation, results);
            });
        });
    }

    private static List<Address> find(Context context, String query) throws Exception {
        if (!Geocoder.isPresent()) return Collections.emptyList();
        Geocoder geocoder = new Geocoder(context, context.getResources().getConfiguration().getLocales().get(0));
        // A bare ZIP code matches postal codes everywhere.
        List<Address> found = ZIP.matcher(query).matches()
                ? Collections.emptyList() : allowed(geocoder.getFromLocationName(query, MAX_RESULTS));
        return found.isEmpty() ? allowed(geocoder.getFromLocationName(query + ", USA", MAX_RESULTS)) : found;
    }

    private static List<Address> allowed(List<Address> addresses) {
        List<Address> kept = new ArrayList<>();
        if (addresses == null) return kept;
        for (Address address : addresses) {
            // "USA" alone is what the geocoder answers when it does not know the place.
            if (COUNTRIES.contains(address.getCountryCode()) && address.hasLatitude() && address.hasLongitude()
                    && address.getAddressLine(0) != null
                    && (address.getAdminArea() != null || !"US".equals(address.getCountryCode()))) {
                kept.add(address);
            }
        }
        return kept;
    }

    private static Object result(Address address, String query, Class<?> resultClass) throws Exception {
        String line = address.getAddressLine(0);
        String zip = address.getPostalCode();
        boolean isZip = query.equals(zip);

        String primary, secondary, full;
        if (isZip) {
            // "New York, NY 10001, USA"
            primary = zip;
            secondary = line.replace(" " + zip, "");
            full = secondary + " (" + zip + ")";
        } else {
            int comma = line.indexOf(", ");
            primary = comma < 0 ? line : line.substring(0, comma);
            secondary = comma < 0 ? "" : line.substring(comma + 2);
            full = line;
        }

        List<String> area = new ArrayList<>();
        for (String part : new String[]{address.getSubAdminArea(), address.getAdminArea(), address.getCountryCode()}) {
            if (part != null) area.add(part);
        }
        // Stands in for Google's place ID. It carries the whole place, so one
        // the app has saved can be opened again later.
        String id = String.join(SEPARATOR, String.valueOf(address.getLatitude()), String.valueOf(address.getLongitude()),
                full, String.join(", ", area));
        List<String> types = Collections.singletonList(isZip ? "postal_code" : "locality");
        return resultClass.getConstructor(String.class, String.class, String.class, String.class, String.class,
                String.class, List.class).newInstance(primary, secondary, primary, secondary, line, id, types);
    }

    /** The app's own description of a chosen search result, or null. */
    public static Object place(String title, String subtitle, String id, List<?> types, Class<?> placeClass,
                               Object locationType, Class<?> boundsClass) {
        try {
            String[] parts = id.split(SEPARATOR, -1);
            return placeClass.getConstructor(String.class, String.class, String.class, String.class, double.class,
                    double.class, locationType.getClass(), String.class, boundsClass, List.class)
                    .newInstance(parts[2], parts[3], title, subtitle, Double.parseDouble(parts[0]),
                            Double.parseDouble(parts[1]), locationType, id, null, types);
        } catch (Exception ex) {
            Log.w(TAG, "place failed: " + ex.getClass().getSimpleName());
            return null;
        }
    }

    /** Filled in by the patch: resumes the coroutine. */
    private static void resume(Object continuation, Object result) {
        throw new IllegalStateException();
    }
}
