package app.hopps.chatbot.hoppler.knowledge;

import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/**
 * The knowledge ends up in answers for the public, so nothing internal may be in it: no code paths, branch names, mail
 * addresses or talk about customers. Used for the shipped files and for every FAQ entry the team saves.
 */
public final class ContentRules {

    private static final List<Pattern> INTERNAL = List.of(Pattern.compile("feat/"), Pattern.compile("fix/"),
            Pattern.compile("\\.java\\b"), Pattern.compile("\\.tsx?\\b"), Pattern.compile("\\bsrc/"),
            Pattern.compile("[\\w.+-]+@[\\w-]+\\.[\\w.-]+"), Pattern.compile("OneDrive", Pattern.CASE_INSENSITIVE),
            Pattern.compile("Kundenanfrage", Pattern.CASE_INSENSITIVE),
            Pattern.compile("\\bintern\\w*", Pattern.CASE_INSENSITIVE));

    /** The public contact address may appear in answers, every other address may not. */
    private static final String PUBLIC_CONTACT = "info@hopps.app";

    private ContentRules() {
    }

    /** What in the text is internal, one entry per pattern that matches. */
    public static List<String> internalContent(String text) {
        List<String> found = new ArrayList<>();
        String checked = text == null ? "" : text.replace(PUBLIC_CONTACT, "");
        for (Pattern pattern : INTERNAL) {
            var matcher = pattern.matcher(checked);
            if (matcher.find()) {
                found.add(matcher.group());
            }
        }
        return found;
    }
}
