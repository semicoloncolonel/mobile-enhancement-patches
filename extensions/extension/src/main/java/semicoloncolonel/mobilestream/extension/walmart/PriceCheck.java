package semicoloncolonel.mobilestream.extension.walmart;

import android.app.Dialog;
import android.content.Context;
import android.content.Intent;
import android.content.res.ColorStateList;
import android.graphics.Bitmap;
import android.graphics.Color;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.RippleDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.util.Log;
import android.view.Gravity;
import android.view.View;
import android.view.ViewGroup;
import android.view.ViewTreeObserver;
import android.webkit.WebResourceError;
import android.webkit.WebResourceRequest;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.widget.Button;
import android.widget.FrameLayout;
import android.widget.LinearLayout;
import android.widget.TextView;

import org.json.JSONArray;
import org.json.JSONObject;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Price check: a card under the product name that reads the item's Camelmart
 * page when it is tapped, and sums up the price table on that page. The full
 * page opens in a panel. A screen with no product name gets a floating button
 * that opens the panel.
 *
 * The card also shows what Walmart's app already knows about the item, and saves
 * its price on the phone. That needs no tap, and nothing is sent.
 *
 * One tap loads one page, and nothing loads without a tap. A check that asks
 * whether you are human is left to the user, in the panel.
 */
@SuppressWarnings("unused")
public final class PriceCheck {
    private static final String TAG = "MSP-Walmart";
    private static final String HOST = "camelmart.com";
    private static final int BLUE = 0xff0053e2;

    // A View tag key must look like an app resource ID (top byte 0x02 or higher).
    private static final int ITEM = 0x7e4d5310;
    private static final int FACTS = 0x7e4d5311;

    /** Camelmart's own chart periods. */
    private static final String[] PERIODS = {"1m", "3m", "6m", "1y", "all"};

    /** How often, and how many times, a loaded page is read before giving up. */
    private static final long READ_DELAY = 1000;
    private static final int READS = 20;

    /** How long the card waits for a page, and how long it keeps a result. */
    private static final long CARD_TIMEOUT = 25_000;
    private static final long KEEP = 60 * 60 * 1000;

    private static final Map<String, Result> RESULTS = new ConcurrentHashMap<>();

    /** Reads the Walmart row of the price table, and the details that tell whether it can be used. */
    private static final String READ = "(function(){"
            + "var t=function(e){return e?e.textContent.replace(/\\s+/g,' ').trim():''};"
            + "var d={};document.querySelectorAll('dt').forEach(function(e){"
            + "var v=e.nextElementSibling;if(v&&v.tagName==='DD')d[t(e)]=t(v)});"
            + "return {cells:Array.from(document.querySelectorAll('tr.pt.walmart td')).map(t),"
            + "sku:d['SKU']||'',scan:d['Last update scan']||'',"
            + "missing:/not yet in our database/i.test((document.body.innerText||'').replace(/\\s+/g,' '))}})()";

    private PriceCheck() {
    }

    /** The chart range, as Camelmart's own link code. The patch replaces the body with its option. */
    public static String range() {
        return "";
    }

    /** The product in the state that the name block is given. The patch replaces the body. */
    public static Object shownProduct(Object state) {
        return null;
    }

    /** The item number of a product. The patch replaces the body. */
    public static String shownItem(Object product) {
        return null;
    }

    /** The class of the badge for an item you bought before. The patch replaces the body. */
    public static String purchasedBadge() {
        return "";
    }

    /** The purchase date in a badge of that class. The patch replaces the body. */
    public static String boughtOn(Object badge) {
        return null;
    }

    /** Injection point: the start of ProductNameView's binder, which runs again when another color or size is picked. */
    public static void productShown(View name, Object state) {
        try {
            Object product = shownProduct(state);
            String id = product == null ? null : shownItem(product);
            if (id == null || !id.matches("[0-9]{1,20}")) return;
            name.setTag(ITEM, id);
            name.setTag(FACTS, null);
            name.setTag(FACTS, facts(name.getContext(), id, product));
        } catch (Throwable t) {
            Log.w(TAG, "could not read the item shown: " + t);
        }
    }

    /** Reads what the app knows about the product, and saves its price on the phone. */
    private static ProductFacts facts(Context c, String id, Object product) {
        try {
            ProductFacts facts = ProductFacts.read(product.toString());
            facts.lastBought = ProductFacts.lastBought(product);
            if (facts.now == null) return facts;
            PriceHistory.Observation price = new PriceHistory.Observation(id, facts.name, facts.seller, facts.now);
            java.util.Calendar today = java.util.Calendar.getInstance();
            today.set(java.util.Calendar.HOUR_OF_DAY, 0);
            today.set(java.util.Calendar.MINUTE, 0);
            for (PriceHistory.Point p : PriceHistory.points(c, price.key)) {
                if (p.time >= today.getTimeInMillis()) continue;
                if (facts.savedHigh == null) facts.savedSince = p.time;
                if (facts.savedHigh == null || p.cents > facts.savedHigh) facts.savedHigh = p.cents;
            }
            PriceHistory.record(c, price);
            return facts;
        } catch (Throwable t) {
            Log.w(TAG, "could not read the product's details: " + t);
            return null;
        }
    }

    /** The item number that [page] shows now, or null when it is not known. */
    public static String itemShown(View page) {
        View name = WalmartViews.byName(page, "product_name_view");
        Object id = name == null ? null : name.getTag(ITEM);
        return id instanceof String ? (String) id : null;
    }

    /** Injection point: the start of onViewCreated on the product page and the scanned product sheet. */
    public static void itemPage(Object fragment, View view) {
        try {
            Bundle args = (Bundle) fragment.getClass().getMethod("getArguments").invoke(fragment);
            String id = args == null ? null : args.getString("itemId");
            if (id == null || !id.matches("[0-9]{1,20}")) return;
            view.post(() -> attach(view, id));
        } catch (Throwable t) {
            Log.w(TAG, "could not add Price check: " + t);
        }
    }

    /** What a page said: a message, or the item's price table. */
    private static final class Result {
        private final String message;
        private final String[] cells;
        private final String scan;
        /** True when the page had a price table for the item. */
        final boolean prices;
        /** Camelmart's highest and average prices in cents, or -1. */
        long high = -1;
        long average = -1;
        final long at = System.currentTimeMillis();

        Result(String message) {
            this.message = message;
            cells = null;
            scan = null;
            prices = false;
        }

        Result(String[] cells, String scan) {
            message = null;
            this.cells = cells;
            this.scan = scan;
            prices = true;
            high = PriceCheckResult.cents(cells[2]);
            average = PriceCheckResult.cents(cells[4]);
        }

        /** The text for the card. The verdict is for [price], the one that Walmart shows now. */
        String text(String price) {
            return prices ? PriceCheckResult.describe(cells, scan, price) : message;
        }
    }

    /** The price that Walmart shows on the page, or null when it is not one exact price. */
    private static String price(View box) {
        View view = WalmartViews.byName(box, "add_to_cart_price");
        if (!(view instanceof TextView) || !view.isShown()) return null;
        String text = ((TextView) view).getText().toString().trim();
        return text.matches("(Now )?\\$[0-9,]+\\.[0-9]{2}") ? text : null;
    }

    private interface Listener {
        /** [result] is null when the page has nothing that can be read. */
        void onRead(Result result);
    }

    private static Result saved(String itemId) {
        Result result = RESULTS.get(itemId);
        return result == null || System.currentTimeMillis() - result.at > KEEP ? null : result;
    }

    // ── The card ────────────────────────────────────────────────────────────

    /** The card for one product page. */
    private static final class Card {
        final LinearLayout view;
        private final Context c;
        private String itemId;
        private final FrameLayout box;
        private final TextView known;
        private ProductFacts facts;
        private final TextView title;
        private final TextView credit;
        private final TextView details;
        private final TextView link;
        private final LinearLayout periods;
        private final FrameLayout chartBox;
        private WebView chart;
        private String chartShown;
        private String period = range().isEmpty() ? "all" : range();
        private WebView web;
        private ViewGroup host;
        private final GradientDrawable shape = new GradientDrawable();
        private int hostPadding;
        private String heading;
        /** The result on the card, and the Walmart price that its verdict is for. */
        private Result result;
        private String judged;
        private boolean expandable;
        private boolean expanded;

        Card(Context c, String itemId, FrameLayout box) {
            this.c = c;
            this.itemId = itemId;
            this.box = box;
            view = new LinearLayout(c);
            view.setOrientation(LinearLayout.VERTICAL);
            view.setId(View.generateViewId());
            view.setPadding(dp(c, 16), dp(c, 8), dp(c, 16), dp(c, 8));

            LinearLayout body = new LinearLayout(c);
            body.setOrientation(LinearLayout.VERTICAL);
            body.setPadding(dp(c, 14), dp(c, 12), dp(c, 14), dp(c, 12));
            shape.setCornerRadius(dp(c, 10));
            body.setBackground(new RippleDrawable(ColorStateList.valueOf(0x220053e2), shape, null));
            view.addView(body, new LinearLayout.LayoutParams(-1, -2));

            known = line(body, 14, false);
            known.setPadding(0, 0, 0, dp(c, 8));
            known.setVisibility(View.GONE);
            title = line(body, 15, true);
            credit = line(body, 13, false);
            credit.setText("Price data and chart from " + HOST);
            credit.setTextColor(0xff515357);
            details = line(body, 14, false);
            periods = new LinearLayout(c);
            body.addView(periods, new LinearLayout.LayoutParams(-1, -2));
            for (String p : PERIODS) {
                TextView t = new TextView(c);
                t.setText(p.equals("all") ? "All" : p);
                t.setTag(p);
                t.setTextSize(14);
                t.setGravity(Gravity.CENTER);
                t.setMinHeight(dp(c, 48));
                t.setOnClickListener(v -> {
                    period = p;
                    drawChart();
                });
                periods.addView(t, new LinearLayout.LayoutParams(0, -2, 1));
            }
            chartBox = new FrameLayout(c);
            body.addView(chartBox, new LinearLayout.LayoutParams(-1, -2));
            link = line(body, 14, true);
            link.setTextColor(BLUE);
            link.setMinHeight(dp(c, 40));
            link.setGravity(Gravity.CENTER_VERTICAL);
            link.setText("See the price history on Camelmart");
            link.setOnClickListener(v -> openPage());
            body.setOnClickListener(v -> {
                if (expandable) expand(!expanded);
                else check();
            });
            start();
        }

        /** Points the card at the item that the page shows now. */
        void item(String id) {
            if (id == null || id.equals(itemId)) return;
            close();
            closeChart();
            itemId = id;
            start();
        }

        /** Shows what Walmart's app knows about the item, above the price history. */
        private void drawFacts() {
            Result saved = saved(itemId);
            String text = facts == null ? "" : facts.describe(saved == null ? -1 : saved.high,
                    saved == null ? -1 : saved.average);
            if (!text.contentEquals(known.getText())) known.setText(text);
            known.setVisibility(text.isEmpty() ? View.GONE : View.VISIBLE);
        }

        private void openPage() {
            String id = itemId;
            open(c, id, price(), result -> {
                if (id.equals(itemId)) show(result, true);
            });
        }

        private void start() {
            Result saved = saved(itemId);
            if (saved == null) {
                result = null;
                set("Check the price history", "Uses Camelmart. Tap to load.", false, true);
            } else {
                // Closed, because opening it loads the chart, and nothing loads without a tap.
                show(saved, false);
            }
        }

        /** The price that Walmart shows for this item, or null when it is not one exact price. */
        private String price() {
            return facts != null && facts.now != null ? PriceHistory.money(facts.now) : PriceCheck.price(box);
        }

        /** Judges the price again when Walmart shows another one than the verdict is for. */
        private void judge() {
            if (result == null || !result.prices) return;
            String price = price();
            if (price != null && !price.equals(judged)) show(result, expanded);
        }

        private TextView line(LinearLayout parent, int size, boolean bold) {
            TextView t = new TextView(c);
            t.setTextSize(size);
            t.setTextColor(0xff2e2f32);
            if (bold) t.setTypeface(t.getTypeface(), android.graphics.Typeface.BOLD);
            parent.addView(t, new LinearLayout.LayoutParams(-1, -2));
            return t;
        }

        /**
         * Sets the text, with the part below the heading open or closed. With
         * [canExpand], a tap on the card opens and closes it.
         */
        private void set(String heading, String text, boolean canExpand, boolean open) {
            this.heading = heading;
            // Green for a good price and red for a high one. The heading says the same in words.
            boolean good = heading.startsWith("Good price");
            boolean high = heading.startsWith("High price");
            shape.setColor(good ? 0xffe9f7ea : high ? 0xfffdeeee : 0xfff2f8fd);
            shape.setStroke(dp(c, 1), good ? 0xff2a8703 : high ? 0xffde1c24 : 0xffb8d4f5);
            title.setTextColor(good ? 0xff1d5f02 : high ? 0xff9b1318 : 0xff2e2f32);
            details.setText(text);
            drawFacts();
            expandable = canExpand;
            expand(open);
        }

        private void expand(boolean open) {
            expanded = open;
            title.setText(!expandable ? heading : heading + (open ? "  \u25B4" : "  \u25BE"));
            details.setVisibility(open && details.length() > 0 ? View.VISIBLE : View.GONE);
            link.setVisibility(open && expandable ? View.VISIBLE : View.GONE);
            boolean priced = result != null && result.prices;
            credit.setVisibility(priced ? View.VISIBLE : View.GONE);
            boolean charted = open && priced;
            periods.setVisibility(charted ? View.VISIBLE : View.GONE);
            chartBox.setVisibility(charted ? View.VISIBLE : View.GONE);
            if (charted) drawChart();
        }

        /** Shows Camelmart's chart image for the chosen period. A tap on it opens the full page. */
        private void drawChart() {
            for (int i = 0; i < periods.getChildCount(); i++) {
                TextView t = (TextView) periods.getChildAt(i);
                boolean on = period.equals(t.getTag());
                t.setSelected(on);
                t.setTextColor(on ? BLUE : 0xff515357);
                t.setTypeface(null, on ? android.graphics.Typeface.BOLD : android.graphics.Typeface.NORMAL);
            }
            String wanted = itemId + "/" + period;
            if (wanted.equals(chartShown)) return;
            chartShown = wanted;
            try {
                float density = c.getResources().getDisplayMetrics().density;
                int width = Math.round(box.getWidth() / density) - 60;
                int height = width * 4 / 5;
                if (chart == null) {
                    chart = new WebView(c);
                    chart.getSettings().setAllowFileAccess(false);
                    chart.getSettings().setAllowContentAccess(false);
                    chart.setVerticalScrollBarEnabled(false);
                    chart.setHorizontalScrollBarEnabled(false);
                    chart.setBackgroundColor(Color.WHITE);
                    chart.setContentDescription("Price history chart");
                    chart.setOnTouchListener((v, e) -> {
                        if (e.getAction() == android.view.MotionEvent.ACTION_UP) openPage();
                        return true;
                    });
                    chartBox.addView(chart, new FrameLayout.LayoutParams(-1, dp(c, height)));
                }
                String image = "https://charts." + HOST + "/us/" + itemId + "/walmart.png?force=1&amp;zero=0&amp;w="
                        + width * 3 / 2 + "&amp;h=" + height * 3 / 2
                        + "&amp;desired=false&amp;legend=1&amp;ilt=1&amp;tp=" + period + "&amp;fo=0&amp;lang=en";
                chart.loadDataWithBaseURL("https://" + HOST + "/", "<meta name=viewport content='width=device-width'>"
                        + "<style>body{margin:0;font:14px sans-serif}img{width:100%;display:block}</style>"
                        + "<img alt='The chart did not load.' src=\"" + image + "\">", "text/html", "utf-8", null);
            } catch (Throwable t) {
                Log.w(TAG, "could not show the chart: " + t);
                chartBox.setVisibility(View.GONE);
            }
        }

        private void closeChart() {
            chartShown = null;
            WebView w = chart;
            chart = null;
            if (w == null) return;
            chartBox.removeView(w);
            w.destroy();
        }

        private void show(Result result, boolean open) {
            this.result = result;
            judged = price();
            if (result == null) {
                set("No price summary yet", "Open Camelmart to see whether it asks you to verify that you are human.",
                        true, true);
                return;
            }
            String text = result.text(judged);
            int end = text.indexOf('\n');
            set(end < 0 ? text : text.substring(0, end), end < 0 ? "" : text.substring(end + 1), true, open);
        }

        /** Loads the item's page once, out of view, and shows what it says. */
        private void check() {
            if (web != null || saved(itemId) != null) return;
            String id = itemId;
            try {
                result = null;
                set("Checking Camelmart\u2026", "", false, true);
                WebView w = webView(c, id, result -> {
                    if (web != null && id.equals(itemId)) finish(result);
                });
                web = w;
                w.setAlpha(0f);
                w.setImportantForAccessibility(View.IMPORTANT_FOR_ACCESSIBILITY_NO_HIDE_DESCENDANTS);
                box.addView(w, 0, new FrameLayout.LayoutParams(1, 1));
                w.postDelayed(() -> {
                    if (web == w) finish(null);
                }, CARD_TIMEOUT);
                w.loadUrl(link(id, range()));
            } catch (Throwable t) {
                Log.w(TAG, "could not check the price: " + t);
                finish(null);
            }
        }

        private void finish(Result result) {
            show(result, true);
            close();
        }

        private void close() {
            WebView w = web;
            web = null;
            if (w == null) return;
            // Not destroyed inside its own callback.
            box.post(() -> {
                box.removeView(w);
                w.destroy();
            });
        }

        /**
         * Puts the card in the space below the product name. That block is a
         * ConstraintLayout with minified layout fields, so the space is made with
         * padding and the card is moved into it.
         */
        boolean place(View page) {
            View found = WalmartViews.byName(page, "product_name_view");
            Object shown = found == null ? null : found.getTag(FACTS);
            boolean changed = shown != facts;
            facts = (ProductFacts) shown;
            item(itemShown(page));
            if (changed) drawFacts();
            judge();
            if (!(found instanceof ViewGroup)) return host != null && host.isAttachedToWindow();
            ViewGroup name = (ViewGroup) found;
            if (host != name) {
                remove();
                host = name;
                hostPadding = name.getPaddingBottom();
                name.setClipToPadding(false);
                name.addView(view, -1, -2);
            }
            int height = view.getHeight();
            if (height == 0) return true;
            int end = 0;
            for (int i = 0; i < name.getChildCount(); i++) {
                View child = name.getChildAt(i);
                if (child != view && child.getVisibility() != View.GONE) end = Math.max(end, child.getBottom());
            }
            // The layout is already as tall as the taller of the two, so only the rest is added.
            int padding = hostPadding + Math.min(end, height);
            if (name.getPaddingBottom() != padding) {
                name.setPadding(name.getPaddingLeft(), name.getPaddingTop(), name.getPaddingRight(), padding);
            }
            float shift = end - view.getTop();
            if (view.getTranslationY() != shift) view.setTranslationY(shift);
            return true;
        }

        private void remove() {
            if (host == null) return;
            host.removeView(view);
            host.setPadding(host.getPaddingLeft(), host.getPaddingTop(), host.getPaddingRight(), hostPadding);
            host = null;
        }

        void destroy() {
            close();
            closeChart();
            remove();
        }
    }

    // ── The button ──────────────────────────────────────────────────────────

    private static void attach(View page, String itemId) {
        try {
            View content = page.getRootView().findViewById(android.R.id.content);
            if (!(content instanceof FrameLayout) || !page.isAttachedToWindow()) return;
            FrameLayout box = (FrameLayout) content;
            Context c = page.getContext();

            TextView pill = new TextView(c);
            pill.setText("Price check");
            pill.setTextSize(15);
            pill.setTextColor(BLUE);
            pill.setGravity(Gravity.CENTER);
            pill.setMinHeight(dp(c, 48));
            pill.setPadding(dp(c, 18), 0, dp(c, 18), 0);
            pill.setElevation(dp(c, 6));
            GradientDrawable shape = new GradientDrawable();
            shape.setColor(Color.WHITE);
            shape.setStroke(dp(c, 1), BLUE);
            shape.setCornerRadius(dp(c, 24));
            pill.setBackground(new RippleDrawable(ColorStateList.valueOf(0x330053e2), shape, null));
            pill.setVisibility(View.GONE);
            Card card = new Card(c, itemId, box);
            pill.setOnClickListener(v -> card.openPage());

            FrameLayout.LayoutParams lp = new FrameLayout.LayoutParams(-2, -2, Gravity.BOTTOM | Gravity.START);
            lp.setMarginStart(dp(c, 16));
            lp.bottomMargin = dp(c, 170);
            box.addView(pill, lp);

            // The button is only for screens without a product name. It stays above the
            // Add to cart bar, and is hidden with the page.
            long shown = System.currentTimeMillis();
            ViewTreeObserver.OnGlobalLayoutListener place = () -> {
                boolean placed = card.place(page) || System.currentTimeMillis() - shown < 5000;
                int visibility = !placed && page.isShown() ? View.VISIBLE : View.GONE;
                if (pill.getVisibility() != visibility) pill.setVisibility(visibility);
                View bar = WalmartViews.byName(box, "add_to_cart_section");
                if (bar == null || !bar.isShown() || bar.getHeight() == 0) return;
                int[] barAt = new int[2];
                int[] boxAt = new int[2];
                bar.getLocationInWindow(barAt);
                box.getLocationInWindow(boxAt);
                int margin = boxAt[1] + box.getHeight() - barAt[1] + dp(c, 12);
                if (margin > 0 && margin < box.getHeight() && Math.abs(margin - lp.bottomMargin) > 2) {
                    lp.bottomMargin = margin;
                    pill.setLayoutParams(lp);
                }
            };
            box.getViewTreeObserver().addOnGlobalLayoutListener(place);
            place.onGlobalLayout();
            box.postDelayed(() -> {
                if (page.isAttachedToWindow()) place.onGlobalLayout();
            }, 5500);
            page.addOnAttachStateChangeListener(new View.OnAttachStateChangeListener() {
                @Override
                public void onViewAttachedToWindow(View v) {
                }

                @Override
                public void onViewDetachedFromWindow(View v) {
                    page.removeOnAttachStateChangeListener(this);
                    ViewTreeObserver observer = box.getViewTreeObserver();
                    if (observer.isAlive()) observer.removeOnGlobalLayoutListener(place);
                    box.post(() -> {
                        box.removeView(pill);
                        card.destroy();
                    });
                }
            });
        } catch (Throwable t) {
            Log.w(TAG, "could not add Price check: " + t);
        }
    }

    // ── The panel ───────────────────────────────────────────────────────────

    static String link(String itemId, String range) {
        String link = "https://" + HOST + "/product/" + itemId;
        return range == null || range.isEmpty() ? link : link + "?tp=" + range;
    }

    private static WebView webView(Context c, String itemId, Listener listener) {
        WebView web = new WebView(c);
        web.getSettings().setJavaScriptEnabled(true);
        web.getSettings().setDomStorageEnabled(true);
        web.getSettings().setAllowFileAccess(false);
        web.getSettings().setAllowContentAccess(false);
        web.setWebViewClient(new Page(c, itemId, listener));
        return web;
    }

    /** Opens the item's page in view, and also gives what it says to [listener]. */
    private static void open(Context c, String itemId, String price, Listener listener) {
        String link = link(itemId, range());
        try {
            Dialog dialog = new Dialog(c, android.R.style.Theme_DeviceDefault_Light_NoActionBar);
            LinearLayout box = new LinearLayout(c);
            box.setOrientation(LinearLayout.VERTICAL);
            box.setBackgroundColor(Color.WHITE);
            box.setFitsSystemWindows(true);

            TextView summary = new TextView(c);
            summary.setTextSize(16);
            summary.setTextColor(Color.BLACK);
            summary.setPadding(dp(c, 20), dp(c, 16), dp(c, 20), dp(c, 12));
            summary.setText("Loading Camelmart\u2026");
            box.addView(summary, new LinearLayout.LayoutParams(-1, -2));

            WebView web = webView(c, itemId, result -> {
                summary.setText(result != null ? result.text(price) : "No price summary for this page. If Camelmart asks "
                        + "you to verify that you are human, do that below.");
                if (result != null) listener.onRead(result);
            });
            box.addView(web, new LinearLayout.LayoutParams(-1, 0, 1));

            LinearLayout buttons = new LinearLayout(c);
            button(buttons, "Open in browser", () -> browse(c, Uri.parse(link)));
            button(buttons, "Close", dialog::dismiss);
            box.addView(buttons, new LinearLayout.LayoutParams(-1, -2));

            dialog.setContentView(box);
            dialog.setOnDismissListener(d -> {
                box.removeView(web);
                web.destroy();
            });
            dialog.show();
            // Dark status bar icons, because the panel is white.
            View decor = dialog.getWindow().getDecorView();
            decor.setSystemUiVisibility(decor.getSystemUiVisibility() | View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR);
            web.loadUrl(link);
        } catch (Throwable t) {
            Log.w(TAG, "could not open Price check: " + t);
            browse(c, Uri.parse(link));
        }
    }

    /** Reads each page once it has loaded, and sends links to other sites to the browser. */
    private static final class Page extends WebViewClient {
        private final Context context;
        private final String itemId;
        private final Listener listener;
        private int load;
        private boolean finished;

        Page(Context context, String itemId, Listener listener) {
            this.context = context;
            this.itemId = itemId;
            this.listener = listener;
        }

        @Override
        public boolean shouldOverrideUrlLoading(WebView web, WebResourceRequest request) {
            Uri url = request.getUrl();
            if (!request.isForMainFrame() || onSite(url)) return false;
            browse(context, url);
            return true;
        }

        @Override
        public void onPageStarted(WebView web, String url, Bitmap icon) {
            load++;
            finished = false;
            // Some pages take very long to finish, long after the prices are on them.
            int started = load;
            web.postDelayed(() -> read(web, started, 1), READ_DELAY);
        }

        @Override
        public void onPageFinished(WebView web, String url) {
            finished = true;
        }

        @Override
        public void onReceivedError(WebView web, WebResourceRequest request, WebResourceError error) {
            if (request.isForMainFrame()) {
                listener.onRead(new Result("Camelmart did not load. Check your connection."));
            }
        }

        private void read(WebView web, int forLoad, int attempt) {
            if (forLoad != load || !web.isAttachedToWindow()) return;
            if (!onSite(Uri.parse(String.valueOf(web.getUrl())))) {
                // The page has not started to show yet.
                if (attempt < READS) web.postDelayed(() -> read(web, forLoad, attempt + 1), READ_DELAY);
                else listener.onRead(null);
                return;
            }
            web.evaluateJavascript(READ, json -> {
                if (forLoad != load) return;
                Result result = null;
                try {
                    result = result(new JSONObject(json), itemId);
                } catch (Throwable t) {
                    Log.w(TAG, "could not read the Camelmart page: " + t);
                }
                // Until the page has had time to load, only a price table is an answer.
                if (result != null && !result.prices && !finished && attempt < READS) result = null;
                if (result != null) {
                    Log.i(TAG, "Camelmart read after " + attempt + " tries, prices: " + result.prices
                            + ", finished: " + finished);
                    if (result.prices) RESULTS.put(itemId, result);
                    listener.onRead(result);
                } else if (attempt < READS) {
                    web.postDelayed(() -> read(web, forLoad, attempt + 1), READ_DELAY);
                } else {
                    listener.onRead(null);
                }
            });
        }
    }

    /** What a page that was read says, or null when it has nothing to show yet. */
    private static Result result(JSONObject page, String itemId) {
        String sku = page.optString("sku");
        if (sku.isEmpty()) {
            return page.optBoolean("missing") ? new Result("Camelmart does not track this item yet.\nIt has started "
                    + "to look the item up, so check again later.") : null;
        }
        if (!sku.equals(itemId)) {
            return new Result("This page is for a different item, so its prices are not compared.");
        }
        JSONArray row = page.optJSONArray("cells");
        String[] cells = new String[row == null ? 0 : row.length()];
        for (int i = 0; i < cells.length; i++) cells[i] = row.optString(i);
        String scan = page.optString("scan");
        if (PriceCheckResult.describe(cells, scan, null) != null) return new Result(cells, scan);
        return new Result("Camelmart has no Walmart price for this item."
                + "\nIt covers only items that Walmart itself sells and ships.");
    }

    private static boolean onSite(Uri url) {
        String host = url.getHost();
        return "https".equals(url.getScheme()) && host != null && (host.equals(HOST) || host.endsWith("." + HOST))
                && (url.getPath() == null || !url.getPath().endsWith("/go"));
    }

    private static void browse(Context c, Uri url) {
        if (!"https".equals(url.getScheme())) return;
        try {
            c.startActivity(new Intent(Intent.ACTION_VIEW, url));
        } catch (Throwable t) {
            Log.w(TAG, "could not open the browser: " + t);
        }
    }

    private static void button(LinearLayout parent, String label, Runnable action) {
        Button b = new Button(parent.getContext(), null, android.R.attr.borderlessButtonStyle);
        b.setText(label);
        b.setAllCaps(false);
        b.setTextColor(BLUE);
        b.setOnClickListener(v -> action.run());
        parent.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
    }

    private static int dp(Context c, int n) {
        return WalmartViews.dp(c, n);
    }
}
