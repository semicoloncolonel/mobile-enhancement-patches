package semicoloncolonel.mobilestream.extension.redcross;

import android.content.Context;
import android.content.pm.PackageInfo;
import android.os.Handler;
import android.os.Looper;
import android.text.format.DateUtils;
import android.util.AtomicFile;
import android.util.Log;

import org.json.JSONArray;
import org.json.JSONObject;

import java.io.File;
import java.io.FileOutputStream;
import java.lang.ref.WeakReference;
import java.nio.charset.StandardCharsets;
import java.util.List;

/**
 * Red Cross Emergency: "Save shelters for offline use".
 *
 * Keeps the last list of shelters and Red Cross sites the app downloaded, as
 * the app's own JSON. A saved list is changed before it is shown: every name
 * starts with the time the list was saved, and a site whose end date has
 * passed is left out. A list older than {@link #MAX_AGE_MS} is not shown.
 */
@SuppressWarnings("unused")
public final class OfflineShelters {
    private static final String TAG = "MSP-SHELTERS";
    private static final String FILE = "msp-shelters.json";
    private static final long MAX_AGE_MS = 3 * DateUtils.DAY_IN_MILLIS;

    private static final long RETRY_MS = 30_000;
    private static final Handler RETRY = new Handler(Looper.getMainLooper());

    /** Whether the list on screen came from the phone. */
    private static volatile boolean showingSaved;
    private static WeakReference<Object> screen = new WeakReference<>(null);

    private OfflineShelters() {
    }

    /** Called when the shelter screen's view model is created. */
    public static void screen(Object viewModel) {
        screen = new WeakReference<>(viewModel);
    }

    // Asks the server again. If that fails too, load() schedules the next try.
    private static void retry() {
        Object viewModel = screen.get();
        if (viewModel == null || !showingSaved) return;
        try {
            viewModel.getClass().getMethod("mspReload").invoke(viewModel);
        } catch (Exception ex) {
            Log.w(TAG, "could not reload the list", ex);
        }
    }

    /** Called with the list in memory. Null makes the app ask the server again. */
    public static List<?> loadedList(List<?> list) {
        return showingSaved ? null : list;
    }

    /** Called after each successful download. Never throws, so the live list is always kept. */
    public static void save(String json) {
        showingSaved = false;
        try {
            Context context = context();
            JSONObject saved = new JSONObject();
            saved.put("version", version(context));
            saved.put("time", System.currentTimeMillis());
            saved.put("list", new JSONObject(json));

            AtomicFile file = file(context);
            FileOutputStream out = file.startWrite();
            try {
                out.write(saved.toString().getBytes(StandardCharsets.UTF_8));
                file.finishWrite(out);
            } catch (Exception ex) {
                file.failWrite(out);
                throw ex;
            }
        } catch (Exception ex) {
            Log.w(TAG, "could not save the list", ex);
        }
    }

    /** Called after a failed download. The saved list, or null if there is none to show. */
    public static String load() {
        try {
            Context context = context();
            AtomicFile file = file(context);
            if (!file.getBaseFile().isFile()) return null;

            JSONObject saved = new JSONObject(new String(file.readFully(), StandardCharsets.UTF_8));
            // Another version of the app may read the list differently.
            if (saved.getLong("version") != version(context)) return null;

            long now = System.currentTimeMillis();
            long time = saved.getLong("time");
            if (time > now || now - time > MAX_AGE_MS) return null;

            String prefix = "Saved " + DateUtils.formatDateTime(context, time,
                    DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH
                            | DateUtils.FORMAT_NO_YEAR) + ": ";
            JSONArray sites = saved.getJSONObject("list").getJSONArray("data");
            JSONArray open = new JSONArray();
            for (int i = 0; i < sites.length(); i++) {
                JSONObject site = sites.getJSONObject(i);
                if (!site.isNull("end_date") && site.getLong("end_date") < now) continue;
                site.put("name", prefix + site.getString("name"));
                open.put(site);
            }
            // With no site left, the app's own connection error is the better answer.
            if (open.length() == 0) return null;

            showingSaved = true;
            RETRY.removeCallbacksAndMessages(null);
            RETRY.postDelayed(OfflineShelters::retry, RETRY_MS);
            Log.i(TAG, "no connection, showing " + open.length() + " saved sites");
            return new JSONObject().put("data", open).toString();
        } catch (Exception ex) {
            Log.w(TAG, "could not read the saved list", ex);
            return null;
        }
    }

    private static AtomicFile file(Context context) {
        return new AtomicFile(new File(context.getFilesDir(), FILE));
    }

    private static long version(Context context) throws Exception {
        PackageInfo info = context.getPackageManager().getPackageInfo(context.getPackageName(), 0);
        return info.getLongVersionCode();
    }

    private static Context context() throws Exception {
        return (Context) Class.forName("android.app.ActivityThread").getMethod("currentApplication").invoke(null);
    }
}
