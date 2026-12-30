package semicoloncolonel.mobilestream.extension.dealseek.misc;

import android.app.Activity;
import android.content.res.Configuration;
import android.content.res.Resources;
import android.graphics.Paint;
import android.text.TextPaint;

/**
 * DealSeek: a dark palette for an app that only has light colors.
 *
 * React Native hands every color to a native setter, and each setter knows
 * what the color is for. The Dark mode patch sends the color through the
 * method here for that role, because the same color needs a different answer
 * in each: white is a card as a background, but stays white as text on an
 * orange button.
 *
 *   background  White cards become dark gray and the pale gray page behind
 *               them darker still. Bright tints, which carry dark text, turn
 *               dark and keep their hue. Brand colors stay.
 *   border      Pale lines become dim lines.
 *   text, icon  Dark and dim colors become light. Light and bright colors
 *               stay.
 *
 * Night is read once, when the app's window is created. A view keeps the color
 * it was given, so following the phone while the app is open would mix the two
 * palettes on one screen.
 */
@SuppressWarnings("unused")
public final class DarkPalette {
    private static final float CARD = 0.115f;
    private static final float PAGE = 0.07f;

    /** The largest gap between channels that still reads as gray. */
    private static final int GRAY_SURFACE = 22;
    private static final int GRAY_TEXT = 40;

    /** Perceived brightness (0 to 1) from which a colored surface carries dark text. */
    private static final float BRIGHT_SURFACE = 0.5f;
    /** Perceived brightness below which colored text is hard to read on a dark card. */
    private static final float DIM_TEXT = 0.22f;

    private static volatile Boolean night;

    private DarkPalette() {
    }

    /** Called as the main activity is created. */
    public static void start(Activity activity) {
        night = isNight(activity.getResources().getConfiguration());
    }

    private static boolean on() {
        Boolean value = night;
        if (value == null) {
            value = isNight(Resources.getSystem().getConfiguration());
            night = value;
        }
        return value;
    }

    private static boolean isNight(Configuration configuration) {
        return (configuration.uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;
    }

    // Hooks. Each leaves the color alone while the phone is in light mode.

    public static Integer background(Integer color) {
        return color == null || !on() ? color : Integer.valueOf(darkBackground(color));
    }

    public static int background(int color) {
        return on() ? darkBackground(color) : color;
    }

    public static int[] gradient(int[] colors) {
        if (colors == null || !on()) return colors;
        int[] dark = new int[colors.length];
        for (int i = 0; i < colors.length; i++) dark[i] = darkBackground(colors[i]);
        return dark;
    }

    public static Integer border(Integer color) {
        return color == null || !on() ? color : Integer.valueOf(darkBorder(color));
    }

    public static int border(int color) {
        return on() ? darkBorder(color) : color;
    }

    public static Integer text(Integer color) {
        return color == null || !on() ? color : Integer.valueOf(darkText(color));
    }

    public static int text(int color) {
        return on() ? darkText(color) : color;
    }

    /** React Native's text color span has just set the paint's color. */
    public static void textSpan(TextPaint paint) {
        if (on()) paint.setColor(darkText(paint.getColor()));
    }

    /** React Native's text background span has just set the paint's bgColor. */
    public static void textBackgroundSpan(TextPaint paint) {
        if (on()) paint.bgColor = darkBackground(paint.bgColor);
    }

    /** An SVG shape's fill or stroke color has just been set on its paint. */
    public static void icon(Paint paint) {
        if (on()) paint.setColor(darkText(paint.getColor()));
    }

    /** React Native's status bar style: light icons over the dark page. */
    public static String statusBarStyle(String style) {
        return on() ? "light-content" : style;
    }

    // The palette.

    static int darkBackground(int color) {
        float[] hsl = hsl(color);
        float l = hsl[2];
        if (chroma(color) <= GRAY_SURFACE) {
            if (l >= 0.985f) return color(color, 0, 0, CARD);
            if (l >= 0.93f) return color(color, 0, 0, PAGE);
            if (l >= 0.5f) return color(color, 0, 0, between(l, 0.5f, 0.36f, 0.93f, 0.17f));
        } else if (l >= 0.75f || luminance(color) >= BRIGHT_SURFACE) {
            return color(color, hsl[0], hsl[1] * between(l, 0.4f, 0.65f, 1f, 0.35f), between(l, 0.4f, 0.23f, 1f, 0.15f));
        }
        // A black button would vanish into the page. A see-through black is a
        // shade over a photo and is already right.
        if (l < 0.2f && (color >>> 24) == 0xFF) return color(color, hsl[0], hsl[1], 0.2f);
        return color;
    }

    static int darkBorder(int color) {
        float[] hsl = hsl(color);
        float l = hsl[2];
        if (chroma(color) <= GRAY_SURFACE) {
            // White outlines are drawn to match the card they sit on.
            if (l >= 0.985f) return color(color, 0, 0, CARD);
            if (l >= 0.5f) return color(color, 0, 0, between(l, 0.5f, 0.4f, 0.985f, 0.18f));
            return darkText(color);
        }
        if (l >= 0.75f) return color(color, hsl[0], hsl[1] * 0.5f, 0.32f);
        return l < 0.3f ? darkText(color) : color;
    }

    static int darkText(int color) {
        float[] hsl = hsl(color);
        float l = hsl[2];
        if (chroma(color) <= GRAY_TEXT) {
            if (l >= 0.65f) return color;
            return color(color, hsl[0], hsl[1] * 0.3f, Math.max(0.65f, 0.95f - l * 0.62f));
        }
        if (luminance(color) >= DIM_TEXT) return color;
        return color(color, hsl[0], hsl[1] * 0.85f, Math.max(l, 0.68f));
    }

    // Color math.

    private static float between(float x, float x0, float y0, float x1, float y1) {
        return y0 + (x - x0) / (x1 - x0) * (y1 - y0);
    }

    private static int chroma(int color) {
        int r = (color >> 16) & 0xFF, g = (color >> 8) & 0xFF, b = color & 0xFF;
        return Math.max(r, Math.max(g, b)) - Math.min(r, Math.min(g, b));
    }

    /** Perceived brightness, 0 to 1 (the relative luminance that WCAG contrast uses). */
    private static float luminance(int color) {
        return 0.2126f * linear((color >> 16) & 0xFF) + 0.7152f * linear((color >> 8) & 0xFF)
                + 0.0722f * linear(color & 0xFF);
    }

    private static float linear(int channel) {
        float c = channel / 255f;
        return c <= 0.04045f ? c / 12.92f : (float) Math.pow((c + 0.055f) / 1.055f, 2.4f);
    }

    /** Hue (0 to 6), saturation, and lightness (0 to 1). */
    private static float[] hsl(int color) {
        float r = ((color >> 16) & 0xFF) / 255f, g = ((color >> 8) & 0xFF) / 255f, b = (color & 0xFF) / 255f;
        float max = Math.max(r, Math.max(g, b)), min = Math.min(r, Math.min(g, b));
        float l = (max + min) / 2f, d = max - min;
        if (d == 0f) return new float[]{0f, 0f, l};
        float s = d / (1f - Math.abs(2f * l - 1f));
        float h = max == r ? (g - b) / d + (g < b ? 6f : 0f) : max == g ? (b - r) / d + 2f : (r - g) / d + 4f;
        return new float[]{h, Math.min(1f, s), l};
    }

    /** The color with this hue, saturation, and lightness, and the alpha of {@code source}. */
    private static int color(int source, float h, float s, float l) {
        float c = (1f - Math.abs(2f * l - 1f)) * s;
        float x = c * (1f - Math.abs(h % 2f - 1f));
        float m = l - c / 2f;
        float r = 0f, g = 0f, b = 0f;
        switch ((int) h % 6) {
            case 0: r = c; g = x; break;
            case 1: r = x; g = c; break;
            case 2: g = c; b = x; break;
            case 3: g = x; b = c; break;
            case 4: r = x; b = c; break;
            default: r = c; b = x; break;
        }
        return (source & 0xFF000000)
                | (Math.round((r + m) * 255f) << 16)
                | (Math.round((g + m) * 255f) << 8)
                | Math.round((b + m) * 255f);
    }
}
