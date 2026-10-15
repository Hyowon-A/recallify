package com.andy.recallify.features.generation.service;

import com.fasterxml.jackson.databind.ObjectMapper;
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

class GeminiServiceTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    @Test
    void rejectsMissingApiKey() {
        assertThatThrownBy(() -> new GeminiService(" ", 5, 6, 30))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("Missing GEMINI_API_KEY environment variable!");
    }

    @Test
    void rejectsNonPositiveBatchSettings() {
        assertThatThrownBy(() -> new GeminiService("key", 0, 6, 30))
                .isInstanceOf(IllegalStateException.class)
                .hasMessage("MCQ generation batch settings must be positive.");
    }

    @Test
    void rejectsMcqCountsOutsideConfiguredRange() {
        GeminiService service = new GeminiService("key", 5, 6, 30);

        assertThatThrownBy(() -> service.generateMcqs("notes", 0L, "easy"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Question count must be at least 1.");
        assertThatThrownBy(() -> service.generateMcqs("notes", 31L, "easy"))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessage("Question count exceeds maximum allowed (30).");
    }

    @Test
    void generatesFlashcardsThroughGeminiResponse() throws Exception {
        try (StubGemini stub = new StubGemini("[{\"front\":\"Q\",\"back\":\"A\"}]")) {
            GeminiService service = service(stub);

            org.assertj.core.api.Assertions.assertThat(service.generateFlashcards("notes", 1L, "easy"))
                    .isEqualTo("[{\"front\":\"Q\",\"back\":\"A\"}]");
        }
    }

    @Test
    void generatesMcqsAndRemovesExactDuplicates() throws Exception {
        String mcq = "{\"question\":\"Why does a plant need light?\",\"option1\":\"To grow\",\"option2\":\"To sleep\",\"option3\":\"To move\",\"option4\":\"To hide\",\"answer\":1}";
        try (StubGemini stub = new StubGemini("[\"Photosynthesis\"]", "[" + mcq + "," + mcq + "]", "[{\"question\":\"Why do leaves use sunlight?\",\"option1\":\"For photosynthesis\",\"option2\":\"To sleep\",\"option3\":\"To move\",\"option4\":\"To hide\",\"answer\":1}]")) {
            GeminiService service = service(stub, 2);

            org.assertj.core.api.Assertions.assertThat(MAPPER.readTree(service.generateMcqs("Plants. Light.", 2L, "easy")))
                    .hasSize(2);
        }
    }

    @Test
    void coversTopicFallbackAndDifficultyGuidance() throws Exception {
        GeminiService service = new GeminiService("key", 5, 6, 30);

        org.assertj.core.api.Assertions.assertThat(invoke(service, "fallbackTopics", new Class[]{String.class, int.class}, "  " + "x".repeat(90) + ". second", 3))
                .asList().hasSize(3);
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "difficultyGuidance", new Class[]{String.class}, "hard"))
                .contains("multi-step");
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "difficultyGuidance", new Class[]{String.class}, "easy"))
                .contains("comprehension");
        org.assertj.core.api.Assertions.assertThat((String) invoke(service, "difficultyGuidance", new Class[]{String.class}, (Object) null))
                .contains("Medium level");
    }

    @Test
    void coversJsonParsingAndLexicalDeduplicationHelpers() throws Exception {
        GeminiService service = new GeminiService("key", 5, 6, 30);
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

    private static Map<String, Object> mcq(String question, String a, String b, String c, String d) {
        return Map.of("question", question, "option1", a, "option2", b, "option3", c, "option4", d, "answer", 1);
    }

    private static Object invoke(Object target, String name, Class<?>[] types, Object... args) throws Exception {
        var method = GeminiService.class.getDeclaredMethod(name, types);
        method.setAccessible(true);
        return method.invoke(target, args);
    }

    private static GeminiService service(StubGemini stub) {
        return service(stub, 5);
    }

    private static GeminiService service(StubGemini stub, int batchSize) {
        GeminiService service = new GeminiService("key", batchSize, 6, 30);
        ReflectionTestUtils.setField(service, "apiUrl", stub.url());
        return service;
    }

    private static final class StubGemini implements AutoCloseable {
        private final HttpServer server;
        private final List<String> responses;
        private int nextResponse;

        private StubGemini(String... responses) throws Exception {
            this.responses = List.of(responses);
            server = HttpServer.create(new InetSocketAddress("127.0.0.1", 0), 0);
            server.createContext("/", exchange -> {
                String response = this.responses.get(nextResponse++);
                byte[] body = MAPPER.writeValueAsBytes(Map.of("candidates", List.of(Map.of("content", Map.of("parts", List.of(Map.of("text", response)))))));
                exchange.sendResponseHeaders(200, body.length);
                exchange.getResponseBody().write(body);
                exchange.close();
            });
            server.start();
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
