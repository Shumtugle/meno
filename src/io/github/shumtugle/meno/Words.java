package io.github.shumtugle.meno;

import android.content.Context;
import android.view.View;
import android.view.ViewGroup;
import android.widget.TextView;

import java.io.ByteArrayOutputStream;
import java.io.File;
import java.io.FileInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.HashMap;
import java.util.Locale;
import java.util.Map;

/**
 * The words of the card in the language chosen. English is spoken by the
 * resources themselves; every other language is a module, a text file of
 * one phrase a line: the English, " = ", and the same in the module's own
 * language. Thirteen modules come inside the app; one more may be brought
 * from a file made from the template the About screen gives away. A
 * phrase the module lacks is said in English, silently.
 *
 * A screen is dressed after it is built: every piece of text on it is
 * looked up line by line, so a long text in several paragraphs is
 * several phrases, not one.
 */
final class Words {

    static final String AUTO = "auto";
    static final String ENGLISH = "en";
    static final String BROUGHT = "file";
    static final String BROUGHT_FILE = "lang-brought.txt";
    static final String TEMPLATE = "lang/template.txt";

    /** The modules that come with the card. */
    static final String[] CODES = {"ar", "de", "es", "fi", "fr", "iw", "kk", "ky", "ru", "sv", "uk", "ur", "zh"};

    private static final Map<String, String> module = new HashMap<>();
    /** The module now read, by the code it answers to; null when none has been read yet. */
    private static String read;
    /** The language the module says it speaks, for the date. */
    private static String spoken;

    private Words() {
    }

    /** The owner's choice as kept: "auto" unless something else was picked. */
    static String choice(Context context) {
        String kept = Keep.of(context).getString(Keep.LANGUAGE, AUTO);
        return kept == null || kept.isEmpty() ? AUTO : kept;
    }

    /** The module that speaks for the choice; English when "auto" finds none for the phone's language. */
    private static String speaker(Context context) {
        String now = choice(context);
        if (!AUTO.equals(now)) {
            return now;
        }
        String phone = Locale.getDefault().getLanguage();
        if ("he".equals(phone)) {
            phone = "iw";
        }
        for (String code : CODES) {
            if (code.equals(phone)) {
                return code;
            }
        }
        return ENGLISH;
    }

    /** The module chosen read, once, and again only when the choice changes. */
    static void read(Context context) {
        String now = speaker(context);
        if (now.equals(read)) {
            return;
        }
        read = now;
        module.clear();
        spoken = null;
        if (ENGLISH.equals(now)) {
            return;
        }
        boolean brought = BROUGHT.equals(now);
        try (InputStream in = brought
            ? new FileInputStream(new File(context.getFilesDir(), BROUGHT_FILE))
            : context.getAssets().open("lang/" + now + ".txt")) {
            String said = parse(text(in), module);
            spoken = brought ? said : now;
        } catch (IOException gone) {
            module.clear();
        }
    }

    /** The module read afresh at the next reading, even under the same choice: a new file was brought. */
    static void forget() {
        read = null;
    }

    /** An English phrase in the language chosen; the phrase itself when the module has none. */
    static String t(String english) {
        if (english == null || module.isEmpty()) {
            return english;
        }
        String said = module.get(english);
        return said == null || said.isEmpty() ? english : said;
    }

    /** Every text on a screen said in the language chosen, line by line. */
    static void dress(View view) {
        if (view instanceof ViewGroup) {
            ViewGroup group = (ViewGroup) view;
            for (int i = 0; i < group.getChildCount(); i++) {
                dress(group.getChildAt(i));
            }
            return;
        }
        if (!(view instanceof TextView) || module.isEmpty()) {
            return;
        }
        TextView field = (TextView) view;
        CharSequence was = field.getText();
        if (was == null || was.length() == 0) {
            return;
        }
        String[] lines = was.toString().split("\n", -1);
        StringBuilder now = new StringBuilder();
        for (int i = 0; i < lines.length; i++) {
            if (i > 0) {
                now.append('\n');
            }
            now.append(lines[i].trim().isEmpty() ? lines[i] : t(lines[i]));
        }
        if (!now.toString().contentEquals(was)) {
            field.setText(now);
        }
    }

    /** The locale the date is written in: the phone's under "auto", else the module's own. */
    static Locale locale(Context context) {
        String now = choice(context);
        if (AUTO.equals(now)) {
            return Locale.getDefault();
        }
        if (BROUGHT.equals(now)) {
            read(context);
            return spoken == null || spoken.isEmpty() ? Locale.getDefault() : new Locale(spoken);
        }
        return new Locale(now);
    }

    /** A module's lines read into a table; the language code its head gives, returned. */
    static String parse(String text, Map<String, String> into) {
        String code = null;
        for (String line : text.split("\n")) {
            String one = line.endsWith("\r") ? line.substring(0, line.length() - 1) : line;
            if (one.startsWith("#")) {
                String said = one.substring(1).trim();
                if (said.startsWith("code:")) {
                    code = said.substring(5).trim();
                }
                continue;
            }
            int cut = one.indexOf(" = ");
            if (cut > 0) {
                into.put(one.substring(0, cut), one.substring(cut + 3).trim());
            }
        }
        return code;
    }

    /** A stream read to the end as text. */
    static String text(InputStream in) throws IOException {
        ByteArrayOutputStream all = new ByteArrayOutputStream();
        byte[] step = new byte[8192];
        for (int n; (n = in.read(step)) > 0; ) {
            all.write(step, 0, n);
        }
        return new String(all.toByteArray(), StandardCharsets.UTF_8);
    }
}
