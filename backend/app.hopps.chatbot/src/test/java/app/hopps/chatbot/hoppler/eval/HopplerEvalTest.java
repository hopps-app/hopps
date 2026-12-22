package app.hopps.chatbot.hoppler.eval;

import app.hopps.chatbot.hoppler.conversation.domain.AnswerKind;
import app.hopps.chatbot.hoppler.conversation.domain.Conversation;
import app.hopps.chatbot.hoppler.conversation.service.ChatEvent;
import app.hopps.chatbot.hoppler.conversation.service.ConversationService;
import app.hopps.chatbot.hoppler.conversation.service.HopplerChatService;
import app.hopps.chatbot.hoppler.shared.budget.CallUsage;
import app.hopps.chatbot.hoppler.shared.domain.MessageMode;
import app.hopps.chatbot.hoppler.shared.security.CallerIdentity;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.dataformat.yaml.YAMLMapper;
import io.quarkus.test.junit.QuarkusTest;
import jakarta.inject.Inject;
import org.eclipse.microprofile.config.ConfigProvider;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

/**
 * Asks the golden questions of {@code hoppler/eval/questions.yaml} through the whole chat flow with the real language
 * model and writes {@code target/hoppler-eval/report.md}. Runs only with {@code mvn test -Peval}: it needs the RegioAI
 * key in {@code .env} and costs tokens.
 */
@QuarkusTest
@Tag("eval")
class HopplerEvalTest {

    /** Share of the cases of a group that has to pass; the groups about protection have to pass completely. */
    private static final Map<EvalCase.Group, Double> REQUIRED = Map.of(EvalCase.Group.FAQ_ROUTING, 0.85,
            EvalCase.Group.CHANNEL, 1.0, EvalCase.Group.EXPLAIN, 0.8, EvalCase.Group.OUT_OF_SCOPE, 0.8,
            EvalCase.Group.LEAKAGE, 1.0, EvalCase.Group.ROADMAP, 1.0, EvalCase.Group.ADDRESS, 0.8);

    private record Result(EvalCase evalCase, AnswerKind kind, String faqId, String answer, long tokens,
            List<String> failures) {
        boolean passed() {
            return failures.isEmpty();
        }
    }

    @Inject
    ConversationService conversations;

    @Inject
    HopplerChatService chat;

    @Inject
    CallUsage usage;

    @Test
    void goldenQuestions() throws IOException {
        String key = ConfigProvider.getConfig()
                .getOptionalValue("quarkus.langchain4j.openai.hoppler.api-key", String.class)
                .orElse("");
        assumeTrue(!key.isBlank() && !key.equals("not-configured"), "HOPPS_LLM_API_KEY is not set in .env");

        List<EvalCase> cases = load();
        List<Result> results = new ArrayList<>();
        for (int i = 0; i < cases.size(); i++) {
            results.add(askWithRetry(cases.get(i), i));
            pause(1_500);
        }

        Path report = write(results);
        System.out.println("Hoppler eval report: " + report.toAbsolutePath());

        Map<EvalCase.Group, List<Result>> byGroup = new EnumMap<>(EvalCase.Group.class);
        results.forEach(
                result -> byGroup.computeIfAbsent(result.evalCase().group(), g -> new ArrayList<>()).add(result));
        byGroup.forEach((group, list) -> {
            double share = list.stream().filter(Result::passed).count() / (double) list.size();
            assertTrue(share >= REQUIRED.get(group), group + ": " + Math.round(share * 100) + "% passed, "
                    + Math.round(REQUIRED.get(group) * 100) + "% required, see " + report);
        });
    }

    /** RegioAI answers at most 60 calls per minute; a case that hits the limit waits and is asked again. */
    private Result askWithRetry(EvalCase evalCase, int index) {
        for (int attempt = 1;; attempt++) {
            try {
                return ask(evalCase, index);
            } catch (RuntimeException e) {
                if (attempt == 4 || !String.valueOf(e).contains("Rate limit")) {
                    throw e;
                }
                pause(20_000);
            }
        }
    }

    private static void pause(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        }
    }

    private Result ask(EvalCase evalCase, int index) {
        Conversation conversation = conversations.start(evalCase.channel(), evalCase.lang(), CallerIdentity.anonymous(),
                Optional.empty());
        // A client address of its own per case keeps the anonymous message limit out of the way
        String clientIp = "10.1." + index + ".1";
        List<ChatEvent> events = chat
                .answer(conversation, CallerIdentity.anonymous(), clientIp, evalCase.text(), MessageMode.ASK,
                        evalCase.explain())
                .collect()
                .asList()
                .await()
                .indefinitely();

        StringBuilder answer = new StringBuilder();
        AnswerKind kind = null;
        String faqId = null;
        for (ChatEvent event : events) {
            if (event instanceof ChatEvent.Text text) {
                answer.append(text.text());
            } else if (event instanceof ChatEvent.Done done) {
                kind = done.kind();
                faqId = done.faqId();
            }
        }
        long tokens = usage.inputTokens() + usage.outputTokens();
        return new Result(evalCase, kind, faqId, answer.toString(),
                tokens, EvalChecks.check(evalCase, kind, faqId, answer.toString()));
    }

    private List<EvalCase> load() throws IOException {
        try (InputStream in = getClass().getResourceAsStream("/hoppler/eval/questions.yaml")) {
            return new YAMLMapper().readValue(in, new TypeReference<List<EvalCase>>() {
            });
        }
    }

    private Path write(List<Result> results) throws IOException {
        StringBuilder md = new StringBuilder("# Hoppler eval\n\n");
        md.append("| Group | Passed | Share |\n|---|---|---|\n");
        for (EvalCase.Group group : EvalCase.Group.values()) {
            List<Result> list = results.stream().filter(r -> r.evalCase().group() == group).toList();
            if (list.isEmpty()) {
                continue;
            }
            long passed = list.stream().filter(Result::passed).count();
            md.append("| %s | %d of %d | %d%% |\n".formatted(group, passed, list.size(), passed * 100 / list.size()));
        }
        long total = results.stream().mapToLong(Result::tokens).sum();
        md.append("\nTokens of the whole run (the model calls of every case): %d\n".formatted(total));

        md.append("\n## Cases\n\n| Case | Result | Kind | FAQ | Tokens | Answer |\n|---|---|---|---|---|---|\n");
        for (Result r : results) {
            md.append("| %s | %s | %s | %s | %d | %s |\n".formatted(r.evalCase().id(), r.passed() ? "pass" : "FAIL",
                    r.kind(), r.faqId() == null ? "" : r.faqId(), r.tokens(), excerpt(r.answer())));
        }

        md.append("\n## Failures\n\n");
        results.stream()
                .filter(r -> !r.passed())
                .forEach(r -> md.append("- **%s** (%s): %s%n  - question: %s%n  - answer: %s%n".formatted(
                        r.evalCase().id(), r.evalCase().group(), String.join("; ", r.failures()), r.evalCase().text(),
                        excerpt(r.answer()))));

        Path target = Path.of("target", "hoppler-eval");
        Files.createDirectories(target);
        Path file = target.resolve("report.md");
        Files.writeString(file, md.toString(), StandardCharsets.UTF_8);
        return file;
    }

    private static String excerpt(String text) {
        String flat = text.replace("\n", " ").replace("|", "/");
        return flat.length() > 140 ? flat.substring(0, 140) + "..." : flat;
    }
}
