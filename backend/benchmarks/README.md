# HTTP generation benchmark

Use this for full generation endpoint timings. To isolate the effect of concurrency, use the [service benchmark](../../docs/performance.md#compare-the-two-execution-modes).

## Prepare a local run

1. From `backend/`, set `GEMINI_API_KEY` in `.env` and run `make up`. Use a test account. These calls consume quota and can incur Gemini charges.
2. Sign in and set `TOKEN` to the access token. Create a disposable set in a folder you own. Set `SET_ID` to the UUID returned in `id` by `POST /api/set/create`.
3. Put a non-sensitive, text-based PDF at `benchmarks/sample.pdf`. Run the command below from `backend/`.

```bash
bash scripts/benchmark_generation.sh \
  --mode mcq \
  --token "$TOKEN" \
  --set-id "$SET_ID" \
  --pdf ./benchmarks/sample.pdf \
  --count 20 --level normal --requests 5 --tag before
```

Each successful request saves items. Use equivalent fresh sets for each comparison and keep the PDF, server conditions, item count and difficulty fixed. Change the tag to `after` for the second run. For cards use `--mode flashcard`.

## Interpret results

[The script](../scripts/benchmark_generation.sh) saves a CSV of HTTP statuses and elapsed seconds plus a summary in `benchmarks/results/`. Check `success_2xx` against `requests` first. The summary computes mean, minimum, maximum and nearest-rank p50 and p95 over **all** responses. A fast error can make the endpoint look faster. With only five requests, p95 is the slowest sample.

Keep the original CSV for comparison. The sample PDF and results directory are ignored by Git.
