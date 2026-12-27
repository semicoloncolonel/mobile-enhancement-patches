package semicoloncolonel.mobilestream.extension.walmart;

import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Turns the price table of a Camelmart product page into a short verdict. The
 * lowest, highest, and average prices are the page's own, for all the time that
 * Camelmart has tracked the item.
 */
final class PriceCheckResult {
    private static final Pattern MONEY = Pattern.compile("\\$\\s*([0-9][0-9,]*)\\.([0-9]{2})");
    private static final Pattern DATE = Pattern.compile("\\(([^)]+)\\)");

    private PriceCheckResult() {
    }

    /**
     * [cells] is the page's Walmart row: the price type, then the lowest, highest,
     * current, and average prices. [shown] is the price on Walmart's own page, which
     * is used in place of Camelmart's current price when it is known. Returns null
     * when the row cannot be read.
     */
    static String describe(String[] cells, String lastScan, String shown) {
        if (cells == null || cells.length < 5) return null;
        long low = cents(cells[1]);
        long high = cents(cells[2]);
        long here = cents(shown);
        long now = here >= 0 ? here : cents(cells[3]);
        long average = cents(cells[4]);
        if (low < 0 || high < low || average <= 0) return null;

        StringBuilder s = new StringBuilder(verdict(low, high, now, average));
        if (here >= 0) s.append("\nWalmart now ").append(money(here));
        else if (now >= 0) s.append("\nCurrent ").append(money(now)).append(since(cells[3]));
        s.append("\nLowest ").append(money(low)).append(dated(cells[1]))
                .append("\nHighest ").append(money(high)).append(dated(cells[2]))
                .append("\nAverage ").append(money(average));
        if (lastScan != null && !lastScan.trim().isEmpty()) {
            s.append("\nCamelmart last checked: ").append(lastScan.trim());
        }
        return s.toString();
    }

    static String verdict(long low, long high, long now, long average) {
        if (now < 0) return "Camelmart has no current price for this item.";
        if (low == high && now == low) return "No price change on record.";
        long percent = Math.round(Math.abs(now - average) * 100.0 / average);
        String compared = percent == 0 ? "about average"
                : percent + "% " + (now < average ? "below" : "above") + " average";
        if (now < low) return "Good price: below the lowest on record, " + compared + ".";
        if (now > high) return "High price: above the highest on record, " + compared + ".";
        if (now <= low) return "Good price: the lowest on record, " + compared + ".";
        if (now >= high) return "High price: the highest on record, " + compared + ".";
        if (percent <= 5) return "Typical price: " + compared + ".";
        return (now < average ? "Good price: " : "High price: ") + compared + ".";
    }

    /** The first dollar amount in [text] in cents, or -1. */
    static long cents(String text) {
        Matcher m = MONEY.matcher(text == null ? "" : text);
        if (!m.find()) return -1;
        try {
            return Long.parseLong(m.group(1).replace(",", "")) * 100 + Long.parseLong(m.group(2));
        } catch (NumberFormatException e) {
            return -1;
        }
    }

    private static String dated(String cell) {
        Matcher m = DATE.matcher(cell);
        return m.find() ? " (" + m.group(1).trim() + ")" : "";
    }

    private static String since(String cell) {
        Matcher m = DATE.matcher(cell);
        return m.find() ? " (since " + m.group(1).trim() + ")" : "";
    }

    private static String money(long cents) {
        return String.format(Locale.US, "$%,d.%02d", cents / 100, cents % 100);
    }
}
