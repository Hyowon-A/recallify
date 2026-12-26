package com.andy.recallify.generation.service;

import com.andy.recallify.generation.api.GenerationFailedException;
import tools.jackson.databind.json.JsonMapper;
import com.sun.net.httpserver.HttpServer;
import org.junit.jupiter.api.Test;
import org.springframework.test.util.ReflectionTestUtils;

import java.net.InetSocketAddress;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoMoreInteractions;

class GeminiServiceTest {
    private static final JsonMapper MAPPER = new JsonMapper();

    @Test
    void rejectsMissingApiKey() {
        assertThatThrownBy(() -> new GeminiService(" ", 10, 2, 20))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Missing GEMINI_API_KEY environment variable!");
    }

    @Test
    void rejectsNonPositiveBatchSettings() {
        assertThatThrownBy(() -> new GeminiService("key", 0, 2, 20))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("MCQ generation batch settings must be positive.");
    }

    @Test
    void rejectsBatchSettingsThatCannotCoverMaxQuestions() {
        assertThatThrownBy(() -> new GeminiService("key", 10, 1, 20))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("batch-size x max-batches must cover max-questions.");
    }

    @Test
    void twentyQuestionsUseOnePlanningCallTwoBatchesAndOneRefill() throws Exception {
        String text = "Alpha ".repeat(200) + "\n" + "Beta ".repeat(200);
        String plan = "[{\"topic\":\"Alpha\",\"start\":0,\"end\":0},{\"topic\":\"Beta\",\"start\":1,\"end\":1}]";
        // Each batch returns 9 unique questions, so the single refill must supply the last 2.
        try (StubGemini stub = new StubGemini(plan, mcqs(0, 9), mcqs(100, 9), mcqs(200, 4))) {
            GeminiService service = service(stub);

            org.assertj.core.api.Assertions.assertThat(MAPPER.readTree(service.generateMcqs(text, 20L, "easy", 1L)))
                    .hasSize(20);
            org.assertj.core.api.Assertions.assertThat(stub.calls()).isEqualTo(4);
        }
    }

    @Test
    void rejectsMcqCountsOutsideConfiguredRange() {
        GeminiService service = new GeminiService("key", 10, 2, 20);

        assertThatThrownBy(() -> service.generateMcqs("notes", 0L, "easy", 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Question count must be at least 1.");
        assertThatThrownBy(() -> service.generateMcqs("notes", 21L, "easy", 1L))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Question count exceeds maximum allowed (20).");
    }

    @Test
    void generatesFlashcardsThroughGeminiResponse() throws Exception {
        try (StubGemini stub = new StubGemini("[{\"front\":\"Q\",\"back\":\"A\"}]")) {
            GeminiService service = service(stub);

            org.assertj.core.api.Assertions.assertThat(service.generateFlashcards("notes", 1L, "easy", 1L))
                    .isEqualTo("[{\"front\":\"Q\",\"back\":\"A\"}]");
        }
    }

    @Test
    void generatesMcqsAndRemovesExactDuplicates() throws Exception {
        String mcq = "{\"question\":\"Why does a plant need light?\",\"option1\":\"To grow\",\"option2\":\"To sleep\",\"option3\":\"To move\",\"option4\":\"To hide\",\"answer\":1}";
        try (StubGemini stub = new StubGemini("[" + mcq + "," + mcq + "]", "[{\"question\":\"Why do leaves use sunlight?\",\"option1\":\"For photosynthesis\",\"option2\":\"To sleep\",\"option3\":\"To move\",\"option4\":\"To hide\",\"answer\":1}]")) {
            GeminiService service = service(stub, 2);

            org.assertj.core.api.Assertions.assertThat(MAPPER.readTree(service.generateMcqs("Plants. Light.", 2L, "easy", 1L)))
                    .hasSize(2);
        }
    }

    @Test
    void coversDifficultyGuidance() throws Exception {
        GeminiService service = new GeminiService("key", 10, 2, 20);

        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "difficultyGuidance", new Class[]{String.class}, "hard"))
                .contains("multi-step");
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "difficultyGuidance", new Class[]{String.class}, "easy"))
                .contains("comprehension");
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "difficultyGuidance", new Class[]{String.class}, (Object) null))
                .contains("Medium level");
    }

    @Test
    void chargesOnceAndKeepsTheChargeWhenGenerationFails() throws Exception {
        var limiter = mock(GeminiRequestLimiter.class);
        try (StubGemini stub = new StubGemini("not json")) {
            var service = new GeminiService("key", 10, 2, 20, limiter);
            ReflectionTestUtils.setField(service, "apiUrl", stub.url());

            assertThatThrownBy(() -> service.generateMcqs("notes", 5L, "easy", 1L))
                    .isInstanceOf(Exception.class);
        }
        verify(limiter).recordRequest(1L);
        verifyNoMoreInteractions(limiter);
    }

    @Test
    void invalidCountIsNotCharged() {
        var limiter = mock(GeminiRequestLimiter.class);
        var service = new GeminiService("key", 10, 2, 20, limiter);

        assertThatThrownBy(() -> service.generateMcqs("notes", 0L, "easy", 1L))
                .isInstanceOf(IllegalArgumentException.class);
        verify(limiter, never()).recordRequest(1L);
    }

    @Test
    void segmentsTextIntoBoundedChunksWithoutLosingWords() {
        String line = "word ".repeat(400); // ~2000 chars on one line
        List<String> segments = GeminiService.segment("Intro\n\n" + line + "\nOutro");

        org.assertj.core.api.Assertions.assertThat(segments).allSatisfy(seg ->
                org.assertj.core.api.Assertions.assertThat(seg.length()).isLessThanOrEqualTo(800));
        org.assertj.core.api.Assertions.assertThat(String.join(" ", segments).split("\\s+"))
                .hasSize(402);
    }

    @Test
    void evenSplitCoversEverySegmentInOrder() {
        org.assertj.core.api.Assertions.assertThat(GeminiService.evenSplit(List.of("a", "b", "c", "d", "e"), 2))
                .extracting(GeminiService.TopicChunk::text)
                .containsExactly("a\nb", "c\nd\ne");
        org.assertj.core.api.Assertions.assertThat(GeminiService.evenSplit(List.of("only"), 2))
                .extracting(GeminiService.TopicChunk::text)
                .containsExactly("only", "only");
    }

    @Test
    void planTopicsSlicesOriginalTextAndFallsBackForInvalidRanges() throws Exception {
        String text = "Alpha ".repeat(200) + "\n" + "Beta ".repeat(200) + "\n" + "Gamma ".repeat(200);
        try (StubGemini stub = new StubGemini("[{\"topic\":\"Alpha\",\"start\":0,\"end\":0},{\"topic\":\"Bad\",\"start\":5,\"end\":9}]")) {
            List<GeminiService.TopicChunk> plan = service(stub).planTopics(text, 2, 10);

            org.assertj.core.api.Assertions.assertThat(plan.get(0).topic()).isEqualTo("Alpha");
            org.assertj.core.api.Assertions.assertThat(plan.get(0).text()).startsWith("Alpha").doesNotContain("Beta");
            org.assertj.core.api.Assertions.assertThat(plan.get(1).topic()).isEqualTo("Part 2");
        }
        try (StubGemini stub = new StubGemini("not json")) {
            org.assertj.core.api.Assertions.assertThat(service(stub).planTopics(text, 2, 10))
                    .extracting(GeminiService.TopicChunk::topic)
                    .containsExactly("Part 1", "Part 2");
        }
    }

    @Test
    void coversJsonParsingAndLexicalDeduplicationHelpers() throws Exception {
        GeminiService service = new GeminiService("key", 10, 2, 20);
        Map<String, Object> first = mcq("A long question about plant cells", "chloroplast", "mitochondria", "nucleus", "vacuole");
        Map<String, Object> similar = mcq("A long question about plant cells", "chloroplast", "mitochondria", "nucleus", "vacuole");
        LinkedHashMap<String, Map<String, Object>> unique = new LinkedHashMap<>();
        List<Object> signatures = new ArrayList<>();
        invoke(service, "tryAddUniqueMcq", new Class[]{Map.class, LinkedHashMap.class, List.class}, first, unique, signatures);
        invoke(service, "tryAddUniqueMcq", new Class[]{Map.class, LinkedHashMap.class, List.class}, similar, unique, signatures);
        org.assertj.core.api.Assertions.assertThat(unique).hasSize(1);
        org.assertj.core.api.Assertions.assertThat((List<?>) invoke(service, "parseJsonArray", new Class[]{String.class}, "[]"))
                .isEmpty();
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "normalize", new Class[]{Object.class}, "  A   B "))
                .isEqualTo("a b");
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "normalize", new Class[]{Object.class}, (Object) null))
                .isEmpty();
        org.assertj.core.api.Assertions.assertThat((Double) invoke(service, "jaccard", new Class[]{Set.class, Set.class}, Set.of(), Set.of()))
                .isEqualTo(1.0);
        org.assertj.core.api.Assertions.assertThat((Double) invoke(service, "cosine", new Class[]{Map.class, double.class, Map.class, double.class}, Map.of("a", 1), 1.0, Map.of("b", 1), 1.0))
                .isEqualTo(0.0);
    }

    /** JSON array of {@code n} lexically distinct MCQs; distinct words keep dedupe from merging them. */
    private static String mcqs(int offset, int n) throws Exception {
        String[] words = {"photosynthesis", "mitochondria", "enzyme", "membrane", "osmosis", "ribosome",
                "chlorophyll", "glucose", "nucleus", "vacuole", "cytoplasm", "diffusion", "protein", "lipid"};
        List<Map<String, Object>> items = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            int k = offset + i;
            String w = words[k % words.length] + k;
            items.add(mcq("Explain " + w + " scenario " + k, "a" + k, "b" + k, "c" + k, "d" + k));
        }
        return MAPPER.writeValueAsString(items);
    }

    private static Map<String, Object> mcq(String question, String a, String b, String c, String d) {
        return Map.of("question", question, "option1", a, "option2", b, "option3", c, "option4", d, "answer", 1);
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        var method = GeminiService.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(target, args);
    }

    @Test
    void retriesProviderErrorsThenSucceeds() throws Exception {
        try (StubGemini stub = new StubGemini("HTTP 503", "HTTP 429", "[{\"front\":\"Q\",\"back\":\"A\"}]")) {
            GeminiService service = service(stub);
            ReflectionTestUtils.setField(service, "retryBackoffMs", 0L);

            org.assertj.core.api.Assertions.assertThat(MAPPER.readTree(service.generateFlashcards("text", 1L, "easy", 1L))).hasSize(1);
            org.assertj.core.api.Assertions.assertThat(stub.calls()).isEqualTo(3);
        }
    }

    @Test
    void givesUpAfterThreeAttemptsAsProviderError() throws Exception {
        try (StubGemini stub = new StubGemini("HTTP 503")) {
            GeminiService service = service(stub);
            ReflectionTestUtils.setField(service, "retryBackoffMs", 0L);

            assertThatThrownBy(() -> service.generateFlashcards("text", 1L, "easy", 1L))
                    .isInstanceOfSatisfying(GenerationFailedException.class,
                            e -> org.assertj.core.api.Assertions.assertThat(e.kind()).isEqualTo(GenerationFailedException.Kind.PROVIDER_ERROR));
            org.assertj.core.api.Assertions.assertThat(stub.calls()).isEqualTo(3);
        }
    }

    @Test
    void doesNotRetryClientErrors() throws Exception {
        try (StubGemini stub = new StubGemini("HTTP 400")) {
            GeminiService service = service(stub);
            ReflectionTestUtils.setField(service, "retryBackoffMs", 0L);

            assertThatThrownBy(() -> service.generateFlashcards("text", 1L, "easy", 1L))
                    .isInstanceOf(GenerationFailedException.class);
            org.assertj.core.api.Assertions.assertThat(stub.calls()).isEqualTo(1);
        }
    }

    @Test
    void malformedMcqOutputIsInvalidOutputAndNotRetried() throws Exception {
        try (StubGemini stub = new StubGemini("not json")) {
            GeminiService service = service(stub);

            assertThatThrownBy(() -> service.generateMcqs("text", 1L, "easy", 1L))
                    .isInstanceOfSatisfying(GenerationFailedException.class,
                            e -> org.assertj.core.api.Assertions.assertThat(e.kind()).isEqualTo(GenerationFailedException.Kind.INVALID_OUTPUT));
        }
    }

    @Test
    void arrayOfNonObjectsIsInvalidOutput() throws Exception {
        try (StubGemini stub = new StubGemini("[1, 2]")) {
            GeminiService service = service(stub);

            assertThatThrownBy(() -> service.generateMcqs("text", 1L, "easy", 1L))
                    .isInstanceOfSatisfying(GenerationFailedException.class,
                            e -> org.assertj.core.api.Assertions.assertThat(e.kind()).isEqualTo(GenerationFailedException.Kind.INVALID_OUTPUT));
        }
    }

    private static GeminiService service(StubGemini stub) {
        return service(stub, 10);
    }

    private static GeminiService service(StubGemini stub, int batchSize) {
        GeminiService service = new GeminiService("key", batchSize, 2, batchSize * 2);
        ReflectionTestUtils.setField(service, "apiUrl", stub.url());
        return service;
    }

    private static final class StubGemini implements AutoCloseable {
        private final HttpServer server;
        private final List<String> responses;
        private final java.util.concurrent.atomic.AtomicInteger nextResponse = new java.util.concurrent.atomic.AtomicInteger();

        private StubGemini(String... responses) throws Exception {
            this.responses = List.of(responses);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String response = this.responses.get(Math.min(nextResponse.getAndIncrement(), this.responses.size() - 1));
                if (response.startsWith("HTTP ")) { // "HTTP 503" replies with that error status and no body
                    exchange.sendResponseHeaders(Integer.parseInt(response.substring(5)), -1);
                    exchange.close();
                    return;
                }
                byte[] body = MAPPER.writeValueAsBytes(Map.of("candidates", List.of(Map.of("content", Map.of("parts", List.of(Map.of("text", response)))))));
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
        }

        private int calls() {
            return nextResponse.get();
        }

        private String url() {
            return "http://127.0.0.1:" + server.getAddress().getPort() + "/";
        }

        @Override
        public void close() {
            server.stop(0);
        }
    }
}
