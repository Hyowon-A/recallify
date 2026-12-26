# Measuring quiz generation

[Architecture](architecture.md) · [HTTP benchmark](../backend/benchmarks/README.md)

## Where the time goes

For a 20-question quiz, [GeminiService](../backend/src/main/java/com/andy/recallify/generation/service/GeminiService.java) can plan two topics and submit two ten-question requests to a per-generation executor. It waits for both futures, then merges their results. If batches take 6 and 8 seconds, the ideal batch stage takes about 8 seconds instead of 14. This example illustrates overlap. Planning, retries, merging and a possible refill add time.

The [default configuration](../backend/src/main/resources/application.yml) allows up to two batches and 20 questions. One batch has no second call to overlap. Flashcards follow a different prompt path.

| Stage | What to inspect |
| --- | --- |
| Planning | The planner assigns ranges of numbered text segments. Missing ranges can fall back to even divisions. |
| Parallel work | Compare the logged batch wall time with the individual batch durations. A slow branch delays the join. |
| Deduplication | Jaccard or cosine similarity of at least 0.80 can flag a duplicate. Check `uniqueAfterBatches`. |
| Refill | One extra round requests the shortfall plus two candidates. Too few unique questions after that fails the request. |
| Provider retries | HTTP 429 and 5xx responses can trigger up to three attempts per call. Retry delays contribute to wall time. |

## Historical result

The original project measurement reported a drop in median quiz generation time from **25 s to 9 s** (64%). The original input, sample count, timing boundary and raw runs are unavailable here. Treat this as a historical observation. It cannot establish how much time batching alone saved or predict current hosted latency.

## Compare the two execution modes

[GenerationBenchmark](../backend/src/test/java/com/andy/recallify/generation/service/GenerationBenchmark.java) reads `backend/benchmarks/sample.pdf` once, then alternates concurrent and sequential calls to the same service. Use a non-sensitive PDF you can send to Gemini. Export `GEMINI_API_KEY` in your shell. This opt-in test makes live calls outside the application quota and may incur charges.

```bash
cd backend
./mvnw test -Dtest=GenerationBenchmark -Dbenchmark=true -Druns=5 -Dcount=20
```

The timer surrounds `generateMcqs`. It excludes PDF extraction, HTTP upload, database writes and review initialisation. The benchmark uses normal difficulty and prints each duration, mean, minimum, maximum and success count for each mode. Inspect the success counts even when Maven exits successfully. The test catches generation exceptions and omits failed runs from the timing summary.

To compare medians, sort successful per-run durations for each mode and take the middle value, averaging the two central values for an even count. Report failures alongside the medians. Keep the PDF, count, model and environment fixed, and record the commit and test date.

## Measure what a user waits for

Use the [HTTP script](../backend/benchmarks/README.md) to include upload, extraction, model work and persistence. This measures one generation request, excluding the preceding set creation and browser rendering. The script includes failed responses in its percentile calculations. Compare the CSV status codes before interpreting p50 or p95. Separate cold starts from warm runs.
