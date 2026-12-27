# Measuring quiz generation

[Architecture](architecture.md) · [HTTP benchmark](../backend/benchmarks/README.md)

## Result

Running the two batches in parallel cut median generation time for a 20-question quiz from **19.5 s to 10.9 s** (44%). All 20 generations succeeded.

| Mode | Median | Mean | Min | Max | Succeeded |
| --- | --- | --- | --- | --- | --- |
| Sequential | 19.5 s | 19.4 s | 17.5 s | 20.5 s | 10/10 |
| Concurrent | 10.9 s | 11.3 s | 9.6 s | 14.6 s | 10/10 |

Measured on 26 December 2026 at commit `1790f2b` with `gemini-3.5-flash-lite`, normal difficulty and a PDF containing 10,732 characters of text. The benchmark ran on a development machine against the live Gemini API and alternated the two modes. Longer documents and hosted requests may take longer.

| Round | 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 |
| --- | --- | --- | --- | --- | --- | --- | --- | --- | --- | --- |
| Concurrent (s) | 12.3 | 14.6 | 12.2 | 11.5 | 9.6 | 11.0 | 10.6 | 10.8 | 10.5 | 10.4 |
| Sequential (s) | 19.7 | 19.3 | 19.7 | 19.5 | 19.0 | 20.5 | 20.1 | 19.6 | 19.0 | 17.5 |

Medians use the unrounded timings. Round 2 of the concurrent runs was the only one that needed a refill, which added 4.6 s.

## Where the time goes

For a 20-question quiz, [GeminiService](../backend/src/main/java/com/andy/recallify/generation/service/GeminiService.java) can plan two topics and submit two ten-question requests to a per-generation executor. It waits for both futures, then merges their results. The slower batch therefore sets the time for that stage. Planning, retries, merging and a possible refill add to it.

The [default configuration](../backend/src/main/resources/application.yml) allows up to two batches and 20 questions. One batch has no second call to overlap. Flashcards follow a different prompt path.

| Stage | What to inspect |
| --- | --- |
| Planning | The planner assigns ranges of numbered text segments. Missing ranges can fall back to even divisions. |
| Parallel work | Compare the logged batch wall time with the individual batch durations. A slow branch delays the join. |
| Deduplication | Jaccard or cosine similarity of at least 0.80 can flag a duplicate. Check `uniqueAfterBatches`. |
| Refill | One extra round requests the shortfall plus two candidates. Too few unique questions after that fails the request. |
| Provider retries | HTTP 429 and 5xx responses can trigger up to three attempts per call. Retry delays contribute to wall time. |

### Would more batches be faster?

Splitting the quiz into more, smaller batches could shorten generation further, because each call writes fewer questions. The trade-off is repetition: batches run independently, so they are more likely to generate the same questions unless the study notes are divided across them. Recallify's planning step gives each batch its own section of the notes for this reason. More batches also leave less text for each one, and any duplicates removed can trigger a refill, which cancels out some of the time saved. Only two batches have been benchmarked here.

## Compare the two execution modes

[GenerationBenchmark](../backend/src/test/java/com/andy/recallify/generation/service/GenerationBenchmark.java) reads `backend/benchmarks/sample.pdf` once, then alternates concurrent and sequential calls to the same service. Use a non-sensitive PDF you can send to Gemini. Export `GEMINI_API_KEY` in your shell. This opt-in test makes live calls outside the application quota and may incur charges.

```bash
cd backend
./mvnw test -Dtest=GenerationBenchmark -Dbenchmark=true -Druns=10 -Dcount=20
```

This is the command behind the result above. It makes 20 generations, ten per mode, and took about five minutes. Lower `-Druns` for a cheaper check.

The benchmark reads the whole PDF and skips the app's limits of 50 pages and 60,000 characters. Use a PDF within both limits, or the timings will cover more text than the app would send.

The timer surrounds `generateMcqs`. It excludes PDF extraction, HTTP upload, database writes and review initialisation. The benchmark uses normal difficulty and prints each duration, mean, minimum, maximum and success count for each mode. Inspect the success counts even when Maven exits successfully. The test catches generation exceptions and omits failed runs from the timing summary.

To compare medians, sort successful per-run durations for each mode and take the middle value, averaging the two central values for an even count. Report failures alongside the medians. Keep the PDF, count, model and environment fixed, and record the commit and test date.

## Measure what a user waits for

Use the [HTTP script](../backend/benchmarks/README.md) to include upload, extraction, model work and persistence. This measures one generation request, excluding the preceding set creation and browser rendering. The script includes failed responses in its percentile calculations. Compare the CSV status codes before interpreting p50 or p95. Separate cold starts from warm runs.
