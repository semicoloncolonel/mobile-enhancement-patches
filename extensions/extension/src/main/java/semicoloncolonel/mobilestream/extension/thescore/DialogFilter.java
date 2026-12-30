package semicoloncolonel.mobilestream.extension.thescore;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;

/** Called from theScore's "Hide prompts and pop-ups" patch. */
@SuppressWarnings("unused")
public final class DialogFilter {
    private DialogFilter() {
    }

    /** The class names of the dialogs to hide, separated by commas. The patch replaces this answer. */
    public static String hiddenDialogs() {
        return "";
    }

    /** Returns the dialogs whose class, and every parent of it, is not hidden. */
    public static List<Object> without(List<?> dialogs) {
        List<String> hidden = Arrays.asList(hiddenDialogs().split(","));
        List<Object> kept = new ArrayList<>();
        for (Object dialog : dialogs) {
            boolean hide = false;
            for (Class<?> type = dialog.getClass(); type != null && !hide; type = type.getSuperclass()) {
                hide = hidden.contains(type.getName());
            }
            if (!hide) kept.add(dialog);
        }
        return kept;
    }
}
