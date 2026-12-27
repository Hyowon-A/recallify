package com.andy.recallify.generation.service;

import com.andy.recallify.generation.api.GenerationFailedException;
import com.andy.recallify.generation.api.GenerationFailedException.Kind;
import tools.jackson.core.JacksonException;
import tools.jackson.core.type.TypeReference;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.json.JsonMapper;
import org.apache.lucene.analysis.Analyzer;
import org.apache.lucene.analysis.TokenStream;
import org.apache.lucene.analysis.en.EnglishAnalyzer;
import org.apache.lucene.analysis.tokenattributes.CharTermAttribute;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;
import org.springframework.stereotype.Service;

import java.io.IOException;
import java.net.SocketTimeoutException;
import java.time.Duration;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CompletionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

@Service
public class GeminiService {
    private static final Logger log = LoggerFactory.getLogger(GeminiService.class);
    private static final JsonMapper MAPPER = new JsonMapper();
    private static final Analyzer LUCENE_ANALYZER = new EnglishAnalyzer();
    private static final double DUPLICATE_SIMILARITY_THRESHOLD = 0.80;
    // Target size of one numbered segment the topic planner can point at.
    private static final int SEGMENT_CHARS = 800;
    // Retry only 429 and 5xx, at most 3 calls in total. Timeouts and bad output are never retried.
    private static final int MAX_ATTEMPTS = 3;
    private static final long MAX_RETRY_AFTER_MS = 10_000;

    private final String apiKey;
    private final RestClient restClient;
    private final String apiUrl;
    private final int batchSize;
    private final int maxBatches;
    private final int maxQuestions;
    private final GeminiRequestLimiter requestLimiter;
    // Run generation batches concurrently; switched off only by GenerationBenchmark to compare.
    boolean parallelBatches = true;
    // Base delay before the first retry; doubles each time. Tests set it to 0.
    long retryBackoffMs = 1000;

    @Autowired
    public GeminiService(
            @Value("${gemini.api-key}") String apiKey,
            @Value("${generation.mcq.batch-size:10}") int batchSize,
            @Value("${generation.mcq.max-batches:2}") int maxBatches,
            @Value("${generation.mcq.max-questions:20}") int maxQuestions,
            GeminiRequestLimiter requestLimiter
    ) {
        if (apiKey == null || apiKey.isBlank()) {
            throw new IllegalStateException("Missing GEMINI_API_KEY environment variable!");
        }
        if (batchSize < 1 || maxBatches < 1 || maxQuestions < 1) {
            throw new IllegalStateException("MCQ generation batch settings must be positive.");
        }
        if ((long) batchSize * maxBatches < maxQuestions) {
            // Otherwise a max-size request would leave questions for the refill call to make up.
            throw new IllegalStateException("batch-size x max-batches must cover max-questions.");
        }
        this.apiKey = apiKey;
        var timeouts = new SimpleClientHttpRequestFactory();
        timeouts.setConnectTimeout(Duration.ofSeconds(10));
        timeouts.setReadTimeout(Duration.ofSeconds(90));
        this.restClient = RestClient.builder().requestFactory(timeouts).build();
        this.apiUrl = "https://generativelanguage.googleapis.com/v1beta/models/gemini-3.5-flash-lite:generateContent";
        this.batchSize = batchSize;
        this.maxBatches = maxBatches;
        this.maxQuestions = maxQuestions;
        this.requestLimiter = requestLimiter;
    }

    public GeminiService(String apiKey, int batchSize, int maxBatches, int maxQuestions) {
        this(apiKey, batchSize, maxBatches, maxQuestions, null);
    }

    /**
     * Call budget per request: 1 topic-planning call (skipped for a single batch), one
     * generation call per batch (max 2 by default), and at most 1 refill call.
     */
    public String generateMcqs(String inputText, Long count, String level, Long userId) throws Exception {
        int targetCount = normalizeTargetCount(count);
        chargeGeneration(userId);
        return buildMcqs(inputText, targetCount, level);
    }

    private String buildMcqs(String inputText, int targetCount, String level) throws Exception {
        int batchCount = Math.min(maxBatches, (int) Math.ceil((double) targetCount / batchSize));
        long startNs = System.nanoTime();
        List<TopicChunk> plan = planTopics(inputText, batchCount, batchSize);
        long planMs = msSince(startNs);
        long batchesStartNs = System.nanoTime();
        // Each batch writes only its own slot; join() makes the writes visible here.
        long[] batchMs = new long[batchCount];

        LinkedHashMap<String, Map<String, Object>> unique = new LinkedHashMap<>();
        List<LexicalSignature> lexicalSignatures = new ArrayList<>();
        // Wait for sibling batches even on failure before releasing the request's slot.
        try (ExecutorService executor = Executors.newFixedThreadPool(parallelBatches ? batchCount : 1)) {
            List<CompletableFuture<List<Map<String, Object>>>> futures = new ArrayList<>();
            int remaining = targetCount;
            for (int i = 0; i < batchCount && remaining > 0; i++) {
                int requestedInBatch = Math.min(batchSize, remaining);
                TopicChunk chunk = plan.get(i);
                int slot = i;
                remaining -= requestedInBatch;

                futures.add(CompletableFuture.supplyAsync(() -> {
                    long batchStartNs = System.nanoTime();
                    try {
                        String batchJson = generateMcqsForTopic(chunk.text(), requestedInBatch, level, chunk.topic(), List.of());
                        return parseJsonArray(batchJson);
                    } catch (Exception e) {
                        throw new CompletionException(e);
                    } finally {
                        batchMs[slot] = msSince(batchStartNs);
                    }
                }, executor));
            }

            for (CompletableFuture<List<Map<String, Object>>> future : futures) {
                for (Map<String, Object> mcq : future.join()) {
                    tryAddUniqueMcq(mcq, unique, lexicalSignatures);
                }
            }
        } catch (CompletionException e) {
            Throwable cause = e.getCause();
            if (cause instanceof Exception ex) {
                throw ex;
            }
            throw e;
        }

        long batchesWallMs = msSince(batchesStartNs);
        int uniqueAfterBatches = unique.size();
        long refillMs = 0;
        int missing = targetCount - unique.size();
        if (missing > 0) {
            long refillStartNs = System.nanoTime();
            // Single refill over the whole text that knows what is already covered; ask for a
            // couple extra because some answers may still be dropped as near-duplicates.
            List<String> covered = unique.values().stream()
                    .map(mcq -> String.valueOf(mcq.get("question")))
                    .toList();
            String refillJson = generateMcqsForTopic(inputText, missing + 2, level, "Concepts not covered yet", covered);
            for (Map<String, Object> mcq : parseJsonArray(refillJson)) {
                tryAddUniqueMcq(mcq, unique, lexicalSignatures);
            }
            refillMs = msSince(refillStartNs);
        }

        log.info("MCQ generation: requested={} plan={}ms{} batches={}ms wall {} parallel={} uniqueAfterBatches={} refill={} total={}ms",
                targetCount, planMs, batchCount > 1 ? "" : " (skipped)", batchesWallMs,
                java.util.Arrays.toString(batchMs), parallelBatches, uniqueAfterBatches,
                missing > 0 ? refillMs + "ms (needed " + missing + ")" : "none", msSince(startNs));

        if (unique.size() < targetCount) {
            throw new GenerationFailedException(Kind.INVALID_OUTPUT, "Could not generate enough unique MCQs. Needed " + targetCount + ", got " + unique.size());
        }

        List<Map<String, Object>> ordered = new ArrayList<>(unique.values());
        return MAPPER.writeValueAsString(ordered.subList(0, targetCount));
    }

    public String generateFlashcards(String inputText, Long count, String level, Long userId) throws Exception {
        int targetCount = normalizeTargetCount(count);
        chargeGeneration(userId);
        return buildFlashcards(inputText, targetCount, level);
    }

    private String buildFlashcards(String inputText, int count, String level) throws Exception {
        String prompt = """
                You are a flashcard generation assistant (CONCISE MODE).

                Create flashcards from this lecture content:
                %s

                Generate exactly %d flashcards at the %s difficulty level.

                Output (STRICT — JSON array only):
                [
                  { "front": "prompt/question", "back": "concise, correct answer (≤ 1–2 short sentences)" }
                ]

                Rules:
                - Use ONLY the lecture content; do not invent facts.
                - Produce exactly %d items; no duplicates; each card self-contained.
                - Mix (approx.): 40%% Definition-Based, 30%% True or False, 30%% Concept→Application.
                - Length caps: front ≤ 100 chars; back ≤ 160 chars (≤ 25 words). No filler.
                - Vary cues; prefer high-yield concepts.

                Style per type:
                1) Definition-Based
                   - front: “What is …?” / “Define …” / “Explain … briefly”
                   - back: single crisp sentence; key terms or formula with symbol meanings.

                2) True or False
                   - front starts with “True or False: …”
                   - back is strictly “True — …” or “False — …” (brief justification).

                3) Concept→Application
                   - front: apply a concept to a simple case (“Which rule applies when …?”, “How do you compute … given …?”)
                   - back: 1–3 key steps or rule summary; short list allowed (use “;”).

                Language:
                - Use the same language as the input text.

                IMPORTANT:
                - Output ONLY the JSON array—no headings, notes, or extra text.
                """.formatted(inputText, count, level, count);

        return callGemini(prompt, "Failed to generate flashcards");
    }

    // One unit per user-facing generation, however many provider calls it makes. Never refunded:
    // a failed generation may still have been billed by Gemini, and the quota exists to cap spend.
    private void chargeGeneration(Long userId) {
        if (requestLimiter != null) requestLimiter.recordRequest(userId);
    }

    private static long msSince(long startNs) {
        return (System.nanoTime() - startNs) / 1_000_000;
    }

    private int normalizeTargetCount(Long count) {
        if (count == null || count < 1) {
            throw new IllegalArgumentException("Question count must be at least 1.");
        }
        if (count > maxQuestions) {
            throw new IllegalArgumentException("Question count exceeds maximum allowed (" + maxQuestions + ").");
        }
        return count.intValue();
    }

    /**
     * Splits the lecture into numbered segments and asks Gemini for one topic plus a
     * contiguous segment range per batch. Gemini returns only indices, so each batch gets
     * an exact excerpt of the original text without the model echoing it back.
     */
    List<TopicChunk> planTopics(String inputText, int topicCount, int questionsPerTopic) {
        List<String> segments = segment(inputText);
        if (topicCount <= 1 || segments.size() <= 1) {
            return Collections.nCopies(topicCount, new TopicChunk("Key concepts", inputText));
        }

        List<TopicChunk> plan = new ArrayList<>();
        try {
            StringBuilder numbered = new StringBuilder();
            for (int i = 0; i < segments.size(); i++) {
                numbered.append('[').append(i).append("] ").append(segments.get(i)).append("\n\n");
            }
            String prompt = """
                    The lecture below is split into numbered segments [0]..[%d].
                    Group it into exactly %d distinct topics for quiz generation.
                    Each topic is one contiguous segment range with enough material for about %d questions.
                    Ranges should not overlap and together should cover the important material.

                    Return a JSON array only, no markdown:
                    [{"topic": "short topic name", "start": 0, "end": 3}]
                    start and end are inclusive segment numbers.

                    Lecture segments:
                    %s
                    """.formatted(segments.size() - 1, topicCount, questionsPerTopic, numbered);

            JsonNode node = MAPPER.readTree(callGemini(prompt, "Failed to plan topics"));
            if (node.isArray()) {
                for (JsonNode item : node) {
                    int start = item.path("start").asInt(-1);
                    int end = item.path("end").asInt(-1);
                    String topic = item.path("topic").asString("").trim();
                    if (start < 0 || end < start || end >= segments.size() || topic.isEmpty()) {
                        continue;
                    }
                    plan.add(new TopicChunk(topic, String.join("\n", segments.subList(start, end + 1))));
                    if (plan.size() == topicCount) {
                        break;
                    }
                }
            }
        } catch (Exception e) {
            // Planning only narrows the input; fall back to an even split below.
        }

        List<TopicChunk> even = evenSplit(segments, topicCount);
        while (plan.size() < topicCount) {
            plan.add(even.get(plan.size()));
        }
        return plan;
    }

    /** Groups lines into segments of roughly SEGMENT_CHARS, splitting over-long lines at spaces. */
    static List<String> segment(String text) {
        List<String> segments = new ArrayList<>();
        StringBuilder current = new StringBuilder();
        for (String line : text.split("\\R")) {
            String rest = line.strip();
            while (rest.length() > SEGMENT_CHARS) {
                int cut = rest.lastIndexOf(' ', SEGMENT_CHARS);
                if (cut <= 0) {
                    cut = SEGMENT_CHARS;
                }
                flush(segments, current);
                segments.add(rest.substring(0, cut).strip());
                rest = rest.substring(cut).strip();
            }
            if (rest.isEmpty()) {
                continue;
            }
            if (current.length() + rest.length() > SEGMENT_CHARS) {
                flush(segments, current);
            }
            if (!current.isEmpty()) {
                current.append('\n');
            }
            current.append(rest);
        }
        flush(segments, current);
        return segments;
    }

    private static void flush(List<String> segments, StringBuilder current) {
        if (!current.isEmpty()) {
            segments.add(current.toString());
            current.setLength(0);
        }
    }

    /** Fallback plan: consecutive, near-equal groups of segments ("Part 1", "Part 2", ...). */
    static List<TopicChunk> evenSplit(List<String> segments, int parts) {
        List<TopicChunk> plan = new ArrayList<>();
        for (int i = 0; i < parts; i++) {
            int start = (int) ((long) i * segments.size() / parts);
            int end = Math.max(start + 1, (int) ((long) (i + 1) * segments.size() / parts));
            List<String> slice = segments.subList(Math.min(start, segments.size() - 1), Math.min(end, segments.size()));
            plan.add(new TopicChunk("Part " + (i + 1), String.join("\n", slice)));
        }
        return plan;
    }

    private String generateMcqsForTopic(
            String inputText,
            int count,
            String level,
            String topic,
            List<String> avoidQuestions
    ) throws Exception {
        String levelGuidance = difficultyGuidance(level);
        String avoid = avoidQuestions.isEmpty()
                ? ""
                : "\nThese questions already exist. Do not repeat or paraphrase them; test different concepts:\n- "
                        + String.join("\n- ", avoidQuestions) + "\n";
        String prompt = """
                You are a question generation assistant.

                Generate exactly %d high-quality MCQs at the %s difficulty level from the lecture content below.
                Focus on this topic:
                %s
                %s
                Output MUST be a JSON array only, no markdown.
                Use this exact shape per item:
                {
                  "question": "...",
                  "option1": "...",
                  "explanation1": "...",
                  "option2": "...",
                  "explanation2": "...",
                  "option3": "...",
                  "explanation3": "...",
                  "option4": "...",
                  "explanation4": "...",
                  "answer": 1
                }

                Strict requirements:
                - Exactly %d items.
                - Only one correct answer per question.
                - answer must be integer 1..4.
                - Avoid repeating question stems or concepts within this batch.
                - Match lecture language.
                - Do not copy sentences from the lecture verbatim into the question stem.
                - Prioritize applied understanding over direct lookup.
                - At least 70%% of questions should require inference/application (scenario, tradeoff, diagnosis, or choosing best approach).
                - Keep pure definition/recall questions to at most 30%%.
                - Distractors must be plausible and same-domain (no obviously silly options).
                - Distractors should be close enough that learner must reason, not guess by elimination.
                - Use common misconceptions and near-miss alternatives as distractors.
                - Explanations must clarify why the correct option is best and why each incorrect option is tempting but wrong.
                - Distribute correct answer indices (1,2,3,4) as evenly as possible across this batch.
                - The difference between most-used and least-used answer index in the batch should be at most 1.
                - Avoid obvious answer-position patterns (e.g., all 2s, or strict repeating sequence).

                Difficulty guidance for this level:
                %s

                Lecture content:
                %s
                """.formatted(count, level, topic, avoid, count, levelGuidance, inputText);

        return callGemini(prompt, "Failed to generate MCQs");
    }

    private String difficultyGuidance(String level) {
        String normalized = level == null ? "" : level.trim().toLowerCase();
        return switch (normalized) {
            case "easy" -> "- Mostly comprehension-level, but avoid trivial wording.\n- Use short scenarios with one reasoning step.";
            case "hard" -> "- Use multi-step reasoning, edge cases, and nuanced tradeoffs.\n- Distractors should reflect expert-level misconceptions.";
            default -> "- Medium level: blend concept understanding with practical application.\n"
                    + "- Use brief real-world/problem-context stems and require selecting best method, diagnosis, or tradeoff.\n"
                    + "- Avoid direct 'what is X' stems unless needed for one or two foundation checks.";
        };
    }

    private List<Map<String, Object>> parseJsonArray(String rawJson) throws Exception {
        JsonNode node;
        try {
            node = MAPPER.readTree(rawJson);
        } catch (JacksonException e) {
            throw new GenerationFailedException(Kind.INVALID_OUTPUT, "Model output is not valid JSON");
        }
        if (node == null || !node.isArray()) {
            throw new GenerationFailedException(Kind.INVALID_OUTPUT, "Model output is not a JSON array");
        }
        try {
            return MAPPER.convertValue(node, new TypeReference<>() {});
        } catch (JacksonException e) {
            throw new GenerationFailedException(Kind.INVALID_OUTPUT, "Model output is not an array of objects");
        }
    }

    private String fingerprintMcq(Map<String, Object> mcq) {
        return normalize(mcq.get("question"))
                + "|" + normalize(mcq.get("option1"))
                + "|" + normalize(mcq.get("option2"))
                + "|" + normalize(mcq.get("option3"))
                + "|" + normalize(mcq.get("option4"));
    }

    private void tryAddUniqueMcq(
            Map<String, Object> mcq,
            LinkedHashMap<String, Map<String, Object>> unique,
            List<LexicalSignature> lexicalSignatures
    ) {
        String exactKey = fingerprintMcq(mcq);
        if (unique.containsKey(exactKey)) {
            return;
        }
        LexicalSignature candidate = buildLexicalSignature(mcq);
        if (isSemanticallyDuplicate(candidate, lexicalSignatures)) {
            return;
        }
        unique.put(exactKey, mcq);
        lexicalSignatures.add(candidate);
    }

    private boolean isSemanticallyDuplicate(LexicalSignature candidate, List<LexicalSignature> existing) {
        for (LexicalSignature current : existing) {
            double jaccard = jaccard(candidate.tokens(), current.tokens());
            double cosine = cosine(candidate.termFrequency(), candidate.norm(), current.termFrequency(), current.norm());
            if (jaccard >= DUPLICATE_SIMILARITY_THRESHOLD || cosine >= DUPLICATE_SIMILARITY_THRESHOLD) {
                return true;
            }
        }
        return false;
    }

    private LexicalSignature buildLexicalSignature(Map<String, Object> mcq) {
        String text = String.join(" ",
                normalize(mcq.get("question")),
                normalize(mcq.get("option1")),
                normalize(mcq.get("option2")),
                normalize(mcq.get("option3")),
                normalize(mcq.get("option4"))
        );
        List<String> tokens = tokenize(text);
        Map<String, Integer> termFrequency = new HashMap<>();
        for (String token : tokens) {
            termFrequency.merge(token, 1, Integer::sum);
        }
        Set<String> tokenSet = new HashSet<>(tokens);
        double norm = Math.sqrt(termFrequency.values().stream()
                .mapToDouble(v -> (double) v * v)
                .sum());
        return new LexicalSignature(tokenSet, termFrequency, norm);
    }

    private List<String> tokenize(String text) {
        if (text == null || text.isBlank()) {
            return List.of();
        }
        try (TokenStream tokenStream = LUCENE_ANALYZER.tokenStream("mcq", text)) {
            CharTermAttribute term = tokenStream.addAttribute(CharTermAttribute.class);
            List<String> tokens = new ArrayList<>();
            tokenStream.reset();
            while (tokenStream.incrementToken()) {
                String token = term.toString();
                if (token.length() > 1) {
                    tokens.add(token);
                }
            }
            tokenStream.end();
            return tokens;
        } catch (IOException e) {
            throw new RuntimeException("Failed to tokenize text for lexical dedupe", e);
        }
    }

    private double jaccard(Set<String> a, Set<String> b) {
        if (a.isEmpty() && b.isEmpty()) {
            return 1.0;
        }
        Set<String> intersection = new HashSet<>(a);
        intersection.retainAll(b);
        Set<String> union = new HashSet<>(a);
        union.addAll(b);
        if (union.isEmpty()) {
            return 0.0;
        }
        return (double) intersection.size() / union.size();
    }

    private double cosine(Map<String, Integer> tfA, double normA, Map<String, Integer> tfB, double normB) {
        if (normA == 0.0 || normB == 0.0) {
            return 0.0;
        }
        Map<String, Integer> small = tfA.size() <= tfB.size() ? tfA : tfB;
        Map<String, Integer> large = tfA.size() <= tfB.size() ? tfB : tfA;
        double dot = 0.0;
        for (Map.Entry<String, Integer> entry : small.entrySet()) {
            Integer other = large.get(entry.getKey());
            if (other != null) {
                dot += (double) entry.getValue() * other;
            }
        }
        return dot / (normA * normB);
    }

    private String normalize(Object value) {
        return value == null ? "" : value.toString().toLowerCase().replaceAll("\\s+", " ").trim();
    }

    private String callGemini(String prompt, String errorPrefix) throws Exception {
        Map<String, Object> requestBody = Map.of(
                "contents", List.of(
                        Map.of(
                                "role", "user",
                                "parts", List.of(Map.of("text", prompt))
                        )
                )
        );

        String response = null;
        for (int attempt = 1; response == null; attempt++) {
            try {
                response = restClient.post()
                        .uri(apiUrl)
                        .header("x-goog-api-key", apiKey)
                        .body(requestBody)
                        .retrieve()
                        .body(String.class);
            } catch (RestClientResponseException e) {
                int status = e.getStatusCode().value();
                boolean retryable = status == 429 || status >= 500;
                if (!retryable || attempt == MAX_ATTEMPTS) {
                    throw new GenerationFailedException(Kind.PROVIDER_ERROR, errorPrefix + ": " + status + " after " + attempt + " attempt(s)");
                }
                log.warn("Gemini returned {}; retrying (attempt {} of {})", status, attempt + 1, MAX_ATTEMPTS);
                sleepBeforeRetry(attempt, e);
            } catch (ResourceAccessException e) {
                Kind kind = e.getCause() instanceof SocketTimeoutException ? Kind.TIMEOUT : Kind.PROVIDER_ERROR;
                throw new GenerationFailedException(kind, errorPrefix + ": " + e.getMessage());
            }
        }

        try {
            Map<String, Object> responseMap = MAPPER.readValue(response, Map.class);
            List<Map<String, Object>> candidates = (List<Map<String, Object>>) responseMap.get("candidates");
            Map<String, Object> content = (Map<String, Object>) candidates.get(0).get("content");
            List<Map<String, Object>> parts = (List<Map<String, Object>>) content.get("parts");
            return parts.get(0).get("text").toString()
                    .replaceAll("^```json\\s*", "")
                    .replaceAll("\\s*```$", "")
                    .trim();
        } catch (RuntimeException e) {
            // Missing candidates, content, parts or text, or a body that is not JSON.
            throw new GenerationFailedException(Kind.INVALID_OUTPUT, errorPrefix + ": unexpected Gemini response shape");
        }
    }

    /** Exponential backoff with jitter; a Retry-After header (seconds) wins, capped. */
    private void sleepBeforeRetry(int attempt, RestClientResponseException e) {
        long delay = retryBackoffMs << (attempt - 1);
        String retryAfter = e.getResponseHeaders() == null ? null : e.getResponseHeaders().getFirst("Retry-After");
        if (retryAfter != null && retryAfter.matches("\\d+")) {
            delay = Math.min(Long.parseLong(retryAfter) * 1000, MAX_RETRY_AFTER_MS);
        }
        if (delay > 0) delay += java.util.concurrent.ThreadLocalRandom.current().nextLong(retryBackoffMs / 4 + 1);
        try {
            Thread.sleep(delay);
        } catch (InterruptedException ie) {
            Thread.currentThread().interrupt();
            throw new GenerationFailedException(Kind.PROVIDER_ERROR, "Interrupted while waiting to retry");
        }
    }

    record TopicChunk(String topic, String text) {
    }

    private record LexicalSignature(Set<String> tokens, Map<String, Integer> termFrequency, double norm) {
    }
}
