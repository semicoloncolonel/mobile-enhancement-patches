package semicoloncolonel.mobilestream.extension.carrotweather;

import android.app.Activity;
import android.view.View;
import android.widget.ImageView;
import android.widget.Toast;

/** Called from the CARROT Weather "Block ads" and "Hide premium upsells" patches. */
@SuppressWarnings("unused")
public final class CarrotUpsells {
    private CarrotUpsells() {
    }

    /** Stands in for ImageView.setVisibility on the app's banner ads. */
    public static void hideAd(ImageView banner, int visibility) {
        banner.setVisibility(View.GONE);
    }

    /** Stands in for the purchase screen when a widget is added without a membership. */
    public static void cancelWidget(Activity activity) {
        Toast.makeText(
                activity.getApplicationContext(),
                "Widgets need Premium, which cannot be bought in a patched app.",
                Toast.LENGTH_LONG
        ).show();
        activity.setResult(Activity.RESULT_CANCELED);
        activity.finish();
    }
}
