package semicoloncolonel.mobilestream.extension.redcross;

import android.util.Log;

import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;

/**
 * Red Cross Emergency: "Public weather radar". The current NEXRAD base
 * reflectivity mosaic from the Iowa Environmental Mesonet, which is in the
 * public domain and refreshed every five minutes.
 */
@SuppressWarnings("unused")
public final class RadarTiles {
    private static final String TAG = "MSP-RADAR";
    private static final String TILES = "https://mesonet.agron.iastate.edu/cache/tile.py/1.0.0/nexrad-n0q-900913/";
    private static final int TIMEOUT_MS = 10_000;

    private RadarTiles() {
    }

    /** A PNG tile, or null for none. Called on the map's own background threads. */
    public static byte[] tile(int x, int y, int zoom) {
        HttpURLConnection connection = null;
        try {
            connection = (HttpURLConnection) new URL(TILES + zoom + "/" + x + "/" + y + ".png").openConnection();
            connection.setConnectTimeout(TIMEOUT_MS);
            connection.setReadTimeout(TIMEOUT_MS);
            if (connection.getResponseCode() != HttpURLConnection.HTTP_OK) return null;
            try (InputStream in = connection.getInputStream()) {
                ByteArrayOutputStream bytes = new ByteArrayOutputStream();
                byte[] buffer = new byte[16 * 1024];
                for (int n; (n = in.read(buffer)) > 0; ) bytes.write(buffer, 0, n);
                return bytes.size() == 0 ? null : bytes.toByteArray();
            }
        } catch (Exception ex) {
            Log.w(TAG, "no radar tile: " + ex);
            return null;
        } finally {
            if (connection != null) connection.disconnect();
        }
    }
}
