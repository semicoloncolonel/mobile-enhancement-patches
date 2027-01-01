package semicoloncolonel.mobilestream.extension.fema;

import android.content.Context;
import android.net.Uri;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.format.DateUtils;
import android.util.Log;
import android.widget.Toast;

import java.io.File;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.nio.charset.StandardCharsets;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Keeps FEMA's Prepare and Recover content readable offline.
 *
 * The FEMA app is a web app. It loads that content (the safety guides, the
 * featured categories, disaster declarations, and the FAQ) as JSON through
 * Capacitor's native HTTP plugin on every visit, and keeps none of it. This
 * class wraps the plugin's request: each successful GET from FEMA's content
 * hosts is saved to the app's private storage, and when the same request
 * later fails or takes too long, because the phone is offline, the connection
 * is poor, or FEMA's servers are down, the saved response is returned instead.
 * A short message says when it was saved.
 *
 * Alert and location requests carry the device's identifier and are never
 * saved.
 */
@SuppressWarnings("unused")
public final class OfflineCache {
    private static final String TAG = OfflineStore.TAG;
    private static final String HANDLER = "com.getcapacitor.plugin.util.HttpRequestHandler";
    private static final String PLUGIN_CALL = "com.getcapacitor.PluginCall";
    private static final String BRIDGE = "com.getcapacitor.Bridge";
    private static final long SLOW_MS = 8_000;
    private static final long NOTICE_INTERVAL_MS = 10 * DateUtils.MINUTE_IN_MILLIS;
    private static long lastNotice;
    private static final String JS_OBJECT = "com.getcapacitor.JSObject";

    private OfflineCache() {
    }

    /** Replaces HttpRequestHandler.request(call, httpMethod, bridge) in CapacitorHttp. */
    public static Object request(Object call, String httpMethod, Object bridge) throws Exception {
        ClassLoader loader = call.getClass().getClassLoader();
        Class<?> callClass = Class.forName(PLUGIN_CALL, false, loader);
        Class<?> bridgeClass = Class.forName(BRIDGE, false, loader);
        Method request = Class.forName(HANDLER, false, loader)
            .getMethod("request", callClass, String.class, bridgeClass);

        Saved saved = saved(call, callClass, httpMethod, bridge, bridgeClass);
        if (saved == null) return invoke(request, call, httpMethod, bridge);

        // The request runs on its own thread, so a slow one can still finish
        // and be saved after the saved copy is shown.
        FutureTask<Object> task = new FutureTask<>(() -> {
            Object answer = invoke(request, call, httpMethod, bridge);
            int status = status(answer);
            if (status >= 200 && status < 300) {
                OfflineStore.savePage(saved.context, saved.key, saved.url, saved.params, answer.toString());
            }
            return answer;
        });
        new Thread(task, "msp-fema-request").start();

        Object response;
        try {
            response = saved.file().isFile() ? task.get(SLOW_MS, TimeUnit.MILLISECONDS) : task.get();
        } catch (TimeoutException e) {
            Object cached = serve(saved, loader, "slow connection");
            if (cached != null) return cached;
            response = task.get();
        } catch (ExecutionException e) {
            Object cached = serve(saved, loader, "no connection");
            if (cached != null) return cached;
            Throwable cause = e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw e;
        }
        // The server is failing (5xx) or turning requests away (403 and 429).
        int status = status(response);
        if (status >= 500 || status == 403 || status == 429) {
            Object cached = serve(saved, loader, "status " + status);
            if (cached != null) return cached;
        }
        return response;
    }

    private static Object invoke(Method request, Object call, String httpMethod, Object bridge) throws Exception {
        try {
            return request.invoke(null, call, httpMethod, bridge);
        } catch (InvocationTargetException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception) throw (Exception) cause;
            throw e;
        }
    }

    /** The saved copy, or null. Tells the user when the content was saved. */
    private static Object serve(Saved saved, ClassLoader loader, String reason) {
        File file = saved.file();
        Object cached = readCached(file, loader);
        if (cached == null) return null;
        Log.i(TAG, reason + ", served saved copy");

        long now = SystemClock.elapsedRealtime();
        synchronized (OfflineCache.class) {
            if (lastNotice != 0 && now - lastNotice < NOTICE_INTERVAL_MS) return cached;
            lastNotice = now;
        }
        String when = DateUtils.formatDateTime(saved.context, file.lastModified(),
                DateUtils.FORMAT_SHOW_DATE | DateUtils.FORMAT_SHOW_TIME | DateUtils.FORMAT_ABBREV_MONTH);
        new Handler(Looper.getMainLooper()).post(() ->
                Toast.makeText(saved.context, "Showing content saved " + when, Toast.LENGTH_LONG).show());
        return cached;
    }

    private static final class Saved {
        final Context context;
        final String key;
        final String url;
        final String params;

        Saved(Context context, String url, String params) {
            this.context = context;
            this.url = url;
            this.params = params;
            this.key = OfflineStore.key(url, params);
        }

        File file() {
            return OfflineStore.page(context, key);
        }
    }

    // Null unless this is a GET of FEMA content.
    private static Saved saved(Object call, Class<?> callClass, String httpMethod, Object bridge,
                               Class<?> bridgeClass) {
        try {
            Method getString = callClass.getMethod("getString", String.class);
            String method = httpMethod != null ? httpMethod : (String) getString.invoke(call, "method");
            if (method != null && !"GET".equalsIgnoreCase(method)) return null;

            String url = (String) getString.invoke(call, "url");
            if (url == null || url.contains("user_token") || url.contains("identifier=")) return null;
            if (!OfflineStore.isContentHost(Uri.parse(url).getHost())) return null;

            Object params = callClass.getMethod("getObject", String.class).invoke(call, "params");
            Context context = (Context) bridgeClass.getMethod("getContext").invoke(bridge);
            return new Saved(context, url, params == null ? null : params.toString());
        } catch (Throwable t) {
            Log.w(TAG, "could not key request", t);
            return null;
        }
    }

    private static int status(Object response) {
        try {
            return (Integer) response.getClass().getMethod("optInt", String.class).invoke(response, "status");
        } catch (Throwable t) {
            return 0;
        }
    }

    private static Object readCached(File file, ClassLoader loader) {
        if (!file.isFile()) return null;
        try {
            String json = new String(OfflineStore.read(file), StandardCharsets.UTF_8);
            return Class.forName(JS_OBJECT, false, loader).getConstructor(String.class).newInstance(json);
        } catch (Throwable t) {
            Log.w(TAG, "could not read saved copy", t);
            return null;
        }
    }
}
