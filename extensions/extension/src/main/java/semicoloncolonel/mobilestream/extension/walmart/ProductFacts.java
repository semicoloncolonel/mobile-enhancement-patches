package semicoloncolonel.mobilestream.extension.walmart;

import java.lang.reflect.Field;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * What Walmart's app knows about the product on the page: the online and store
 * prices, the price it says the item used to be, how many are available, and when
 * you last bought it. It is read from the product's toString(), which keeps the
 * real field names, because the fields are minified differently in each build.
 */
final class ProductFacts {
    private static final String INFO = "(?s)^Product\\(minimalProduct=MinimalProduct\\(priceInfo=ProductPriceInfo\\(";
    private static final Pattern PRICE_INFO = Pattern.compile(INFO + "(.*?)\\), fulfillmentBadge=");
    private static final Pattern NO_RANGE = Pattern.compile("^priceRange=(null,|ProductPriceRange\\(minPrice=null, maxPrice=null,)");
    private static final Pattern NOW = Pattern.compile(", currentPrice=ProductPrice\\((priceString=.*?, price=[^,)]*)");
    private static final Pattern WAS = Pattern.compile(", wasPrice=WasPrice\\((priceString=.*?, price=[^,)]*)");
    private static final Pattern STORE = Pattern.compile(
            ", storePrice=StorePrice\\(currentPrice=ProductPrice\\((priceString=.*?, price=[^,)]*)");
    private static final Pattern NUMBER = Pattern.compile(", price=([0-9.]+)$");
    /** Walmart sends some prices as text only, such as "$24.99". A range or "From $5" is not one exact price. */
    private static final Pattern TEXT = Pattern.compile("^priceString=\\$([0-9,]+\\.[0-9]{2}), price=");
    private static final Pattern NAME = Pattern.compile(", name=(.*?), suppressReviews=");
    private static final Pattern SELLER = Pattern.compile(", sellerName=(.*?), [a-zA-Z]+=");
    private static final Pattern OPTION = Pattern.compile(
            "(Pickup|Delivery|Shipping)OptionV2\\(selected=[^,]*, intent=[^,]*, availableQuantity=([^,]*), maxOrderQuantity=([0-9]+),");

    /** Prices in cents, or null when Walmart did not send one exact price. */
    Long now;
    Long was;
    Long store;
    String name = "";
    String seller = "";
    String lastBought;
    /** How many are available each way: pickup, delivery, and shipping. -1 when Walmart does not say. */
    final long[] available = {-1, -1, -1};
    /** The most you can order each way, which Walmart sends more often. 99 and up is its general limit. */
    final long[] limits = {-1, -1, -1};

    /** The highest price this phone had saved for the item before today, and the day of the first one. */
    Long savedHigh;
    long savedSince;

    static ProductFacts read(String product) {
        ProductFacts facts = new ProductFacts();
        String info = group(PRICE_INFO, product);
        if (info != null) {
            // A price range is not one exact price. Without one, the range is null or its prices are.
            if (NO_RANGE.matcher(info).find()) facts.now = amount(group(NOW, info));
            facts.was = amount(group(WAS, info));
            facts.store = amount(group(STORE, info));
        }
        String name = group(NAME, product);
        if (name != null) facts.name = name.trim();
        String seller = group(SELLER, product);
        if (seller != null) facts.seller = seller.trim();
        int from = product.indexOf(", fulfillmentOptions=");
        Matcher m = OPTION.matcher(product);
        if (from >= 0) m.region(from, product.length());
        while (m.find()) {
            int way = m.group(1).equals("Pickup") ? 0 : m.group(1).equals("Delivery") ? 1 : 2;
            if (m.group(2).matches("[0-9.]+")) facts.available[way] = (long) Double.parseDouble(m.group(2));
            long limit = Long.parseLong(m.group(3));
            if (limit < 99) facts.limits[way] = limit;
        }
        return facts;
    }

    private static Long amount(String price) {
        if (price == null) return null;
        String number = group(NUMBER, price);
        if (number == null) {
            number = group(TEXT, price);
            if (number != null) number = number.replace(",", "");
        }
        Long cents = PriceHistory.cents(number);
        return cents == null || cents == 0 ? null : cents;
    }

    /** The purchase date in one of the product's badge lists, or null. */
    static String lastBought(Object product) throws Exception {
        for (Field field : product.getClass().getDeclaredFields()) {
            if (field.getType() != List.class) continue;
            field.setAccessible(true);
            List<?> list = (List<?>) field.get(product);
            if (list == null) continue;
            for (Object entry : list) {
                if (entry == null || !entry.getClass().getName().equals(PriceCheck.purchasedBadge())) continue;
                String date = PriceCheck.boughtOn(entry);
                if (date != null && !date.trim().isEmpty()) return date(date.trim());
            }
        }
        return null;
    }

    static String date(String text) {
        if (!text.matches("\\d{4}-\\d{2}-\\d{2}.*")) return text;
        try {
            Date day = new SimpleDateFormat("yyyy-MM-dd", Locale.US).parse(text.substring(0, 10));
            return new SimpleDateFormat("MMM d, yyyy", Locale.US).format(day);
        } catch (Exception e) {
            return text;
        }
    }

    /** The lines for the card. [high] and [average] are Camelmart's, in cents, or -1 before it is read. */
    String describe(long high, long average) {
        List<String> lines = new ArrayList<>();
        if (store != null && now != null) {
            if (store.equals(now)) lines.add("Your store: " + money(store) + ", the same as online");
            else lines.add("Your store: " + money(store) + ", " + money(Math.abs(store - now))
                    + (store > now ? " more" : " less") + " than online");
        } else if (store != null) {
            lines.add("Your store: " + money(store));
        }
        String counts = counts(available);
        if (!counts.isEmpty()) lines.add("Available: " + counts);
        else if (!(counts = counts(limits)).isEmpty()) lines.add("Most you can order: " + counts);
        if (lastBought != null) lines.add("Last bought: " + lastBought);
        String claim = claim(high, average);
        if (claim != null) lines.add(claim);
        return String.join("\n", lines);
    }

    private static String counts(long[] ways) {
        List<String> parts = new ArrayList<>();
        if (ways[0] > 0 && ways[0] == ways[1]) {
            parts.add(ways[0] + " for pickup or delivery");
        } else {
            if (ways[0] > 0) parts.add(ways[0] + " for pickup");
            if (ways[1] > 0) parts.add(ways[1] + " for delivery");
        }
        if (ways[2] > 0) parts.add(ways[2] + " to ship");
        return String.join(", ", parts);
    }

    /** Compares the "was" price with the prices on record, or null when there is nothing to compare. */
    String claim(long high, long average) {
        if (was == null || now == null || was <= now) return null;
        String claim = "Walmart says it was " + money(was) + ". ";
        if (high > 0 && was > high) return claim + "The highest price Camelmart has on record is " + money(high) + ".";
        if (average > 0) {
            long saving = average - now;
            return claim + (saving > 0 ? "Compared with the average on Camelmart, you save " + money(saving)
                    + ", not " + money(was - now) + "."
                    : saving == 0 ? "It costs the same as the average on Camelmart."
                    : "It costs " + money(-saving) + " more than the average on Camelmart.");
        }
        if (savedHigh == null) return null;
        String since = new SimpleDateFormat("MMM d", Locale.US).format(new Date(savedSince));
        return claim + (was > savedHigh ? "The highest price your phone has saved since " + since + " is "
                + money(savedHigh) + "." : "Your phone has saved a price that high: " + money(savedHigh) + ".");
    }

    private static String money(long cents) {
        return PriceHistory.money(cents);
    }

    private static String group(Pattern pattern, String text) {
        Matcher m = pattern.matcher(text);
        if (!m.find()) return null;
        String value = m.group(1);
        return value.equals("null") ? null : value;
    }
}
