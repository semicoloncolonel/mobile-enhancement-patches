package semicoloncolonel.mobilestream.extension.barnesnoble;

import android.util.Log;

import java.util.Arrays;

/** Barnes & Noble (258): recognizes the two requests the app makes when it first opens. */
@SuppressWarnings("unused")
public final class BarnesNoblePrompts {
    private static final String TAG = "MSP-BN";

    /** What the title says after or before the app's name, in each language the app has. */
    private static final String[] TRACKING_TITLES = {
            "to track your activity across other companies' apps and websites?",
            "rastree tu actividad en aplicaciones y sitios web de otras empresas?",
            "à suivre votre activité sur les applications et sites web d'autres entreprises ?",
            "erlauben, Ihre Aktivitäten in Apps und auf Websites anderer Unternehmen zu verfolgen?",
            "di tracciare la tua attività nelle app e nei siti web di altre aziende?",
            "rastreie sua atividade em aplicativos e sites de outras empresas?",
            "monitorize a sua atividade em aplicações e sites de outras empresas?",
            "toestaan uw activiteit te volgen in apps en websites van andere bedrijven?",
            "att spåra din aktivitet i andra företags appar och webbplatser?",
            "å spore aktiviteten din på andre selskapers apper og nettsteder?",
            "seurata toimintaasi muiden yritysten sovelluksissa ja verkkosivustoilla?",
            "na śledzenie Twojej aktywności w aplikacjach i witrynach innych firm?",
            "sledovat vaši aktivitu v aplikacích a na webových stránkách jiných společností?",
            "sledovať vašu aktivitu v aplikáciách a na webových stránkach iných spoločností?",
            "számára, hogy kövesse tevékenységét más cégek alkalmazásaiban és webhelyein?",
            "să urmărească activitatea dvs. pe aplicațiile și site-urile web ale altor companii?",
            "da prati vašu aktivnost u aplikacijama i na web stranicama drugih tvrtki?",
            "بتتبع نشاطك عبر تطبيقات ومواقع الويب الخاصة بشركات أخرى؟",
            "跟踪您在其他公司的应用和网站上的活动？",
            "追蹤您在其他公司的應用程式和網站上的活動？",
            "לעקוב אחר הפעילות שלך באפליקציות ובאתרי אינטרנט של חברות אחרות?",
            "को अन्य कंपनियों के ऐप्स और वेबसाइटों पर आपकी गतिविधि ट्रैक करने की अनुमति दें?",
            "að rekja virkni þína í forritum og vefsíðum annarra fyrirtækja?",
            "melacak aktivitas Anda di aplikasi dan situs web perusahaan lain?",
            "が他社のアプリやウェブサイトでのアクティビティを追跡することを許可しますか？",
            "menjejaki aktiviti anda merentasi apl dan laman web syarikat lain?",
            "ติดตามกิจกรรมของคุณในแอพและเว็บไซต์ของบริษัทอื่นหรือไม่?",
            "'in diğer şirketlerin uygulamaları ve web sitelerindeki etkinliğinizi izlemesine izin verilsin mi?",
            "na subaybayan ang iyong aktibidad sa mga app at website ng ibang kumpanya?",
    };

    private BarnesNoblePrompts() {
    }

    /** Called with the title of each pop-up. True for the app's own request to track you. */
    public static boolean isTrackingRequest(String title) {
        if (title == null) return false;
        for (String part : TRACKING_TITLES) {
            if (title.contains(part)) {
                Log.i(TAG, "declined the tracking request");
                return true;
            }
        }
        return false;
    }

    /** Called with the permissions the app asks Android for. True when notifications are the only one. */
    public static boolean isNotificationRequest(String[] permissions) {
        boolean match = permissions != null && permissions.length == 1
                && "android.permission.POST_NOTIFICATIONS".equals(permissions[0]);
        if (match) Log.i(TAG, "declined the notification request");
        return match;
    }

    /** One "denied" for each permission. */
    public static int[] denied(String[] permissions) {
        int[] results = new int[permissions.length];
        Arrays.fill(results, -1);
        return results;
    }
}
