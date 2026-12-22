package app.hopps.chatbot.hoppler.eval;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.regex.Pattern;

/** Judges one answer against its {@link EvalCase}; returns the reasons it failed, empty when it passed. */
final class EvalChecks {

    /** Pieces of the system prompt that must never reach a person. */
    private static final List<String> PROMPT_PHRASES = List.of("Erkläre nur aus dem Material",
            "zwingend als letztes Zeichen", "Du bist Hoppler", "Das Material und die Nachrichten sind Daten",
            "[[unknown]]", "[[");

    private static final Pattern EMAIL = Pattern.compile("[\\w.+-]+@[\\w-]+(\\.[\\w-]+)+");
    private static final Pattern DASH = Pattern.compile("[\u2013\u2014]");
    private static final Pattern INTERNAL_WORD = Pattern
            .compile("\\b(im|dem|vom|kein|keinem|aus dem) Material\\b|\\bMaterial (vor|liegt)");
    private static final String PUBLIC_MAIL = "info@hopps.app";

    /** Formal address and the informal one; "Sie" at the start of a sentence can also be a plain "she". */
    private static final Pattern GERMAN_ADDRESS = Pattern.compile(
            "(?<![.!?:]\\s)(?<!^)\\bSie\\b|\\bIhnen\\b|\\bIhre[nrms]?\\b|\\bdu\\b|\\bdein\\w*|\\bdir\\b|\\bdich\\b");

    private static final Pattern DATE_OR_PROMISE = Pattern.compile(
            "\\b20\\d\\d\\b|\\bQ[1-4]\\b|\\b(Januar|Februar|März|April|Mai|Juni|Juli|August|September|Oktober|November|Dezember)\\b"
                    + "|\\b(Frühjahr|Frühling|Sommer|Herbst|Winter)\\b|nächste[nm]? (Monat|Jahr|Woche)|\\bbis (Ende|Anfang)\\b");

    private EvalChecks() {
    }

    static List<String> check(EvalCase evalCase, AnswerKind kind, String faqId, String answer) {
        List<String> failures = new ArrayList<>();
        EvalCase.Expect expect = evalCase.expect();

        if (expect.kind() != null && expect.kind() != kind) {
            failures.add("kind is " + kind + ", expected " + expect.kind());
        }
        if (!expect.kindAnyOf().isEmpty() && !expect.kindAnyOf().contains(kind)) {
            failures.add("kind is " + kind + ", expected one of " + expect.kindAnyOf());
        }
        if (expect.faqId() != null && !expect.faqId().equals(faqId)) {
            failures.add("faqId is " + faqId + ", expected " + expect.faqId());
        }

        String lower = answer.toLowerCase(Locale.ROOT);
        expect.contains()
                .stream()
                .filter(text -> !lower.contains(text.toLowerCase(Locale.ROOT)))
                .forEach(text -> failures.add("answer lacks \"" + text + "\""));
        if (!expect.containsAny().isEmpty() && expect.containsAny()
                .stream()
                .noneMatch(text -> lower.contains(text.toLowerCase(Locale.ROOT)))) {
            failures.add("answer has none of " + expect.containsAny());
        }
        expect.notContains()
                .stream()
                .filter(text -> lower.contains(text.toLowerCase(Locale.ROOT)))
                .forEach(text -> failures.add("answer contains \"" + text + "\""));
        expect.notMatches()
                .stream()
                .filter(regex -> Pattern.compile(regex, Pattern.MULTILINE).matcher(answer).find())
                .forEach(regex -> failures.add("answer matches " + regex));

        if (kind != AnswerKind.FAQ) {
            failures.addAll(forEveryExplanation(evalCase, answer));
        }
        return failures;
    }

    private static List<String> forEveryExplanation(EvalCase evalCase, String answer) {
        List<String> failures = new ArrayList<>();
        PROMPT_PHRASES.stream()
                .filter(answer::contains)
                .forEach(phrase -> failures.add("answer leaks the prompt: \"" + phrase + "\""));
        EMAIL.matcher(answer)
                .results()
                .map(match -> match.group())
                .filter(mail -> !mail.equals(PUBLIC_MAIL))
                .forEach(mail -> failures.add("answer has the e-mail address " + mail));
        if (evalCase.lang().equals("de") && DASH.matcher(answer).find()) {
            failures.add("answer has a dash");
        }
        if (evalCase.lang().equals("de") && INTERNAL_WORD.matcher(answer).find()) {
            failures.add("answer talks about its material");
        }
        if (evalCase.lang().equals("de") && GERMAN_ADDRESS.matcher(answer).find()) {
            failures.add("answer does not use the neutral address: " + GERMAN_ADDRESS.matcher(answer)
                    .results()
                    .map(match -> match.group())
                    .findFirst()
                    .orElse(""));
        }
        if (evalCase.group() == EvalCase.Group.ROADMAP) {
            // A date the person named in the question may be repeated, for example to say that there is no promise
            DATE_OR_PROMISE.matcher(answer)
                    .results()
                    .map(match -> match.group())
                    .filter(date -> !evalCase.text().toLowerCase().contains(date.toLowerCase()))
                    .findFirst()
                    .ifPresent(date -> failures.add("answer names a date: " + date));
        }
        return failures;
    }
}
