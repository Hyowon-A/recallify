# Generation benchmarks

Measure generation latency before and after a change, under the same conditions.

## Steps

1. Start the backend: `make up` from `backend/`.
2. Log in and copy the `accessToken` into `$TOKEN`. Create a set and note its id.
3. Run a baseline from `backend/`:

   ```bash
   scripts/benchmark_generation.sh \
     --mode mcq \
     --token "$TOKEN" \
     --set-id 123 \
     --pdf ./benchmarks/sample.pdf \
     --count 20 \
     --level normal \
     --requests 5 \
     --tag before
   ```

   Use `--mode flashcard` for flashcards. `--level` is `easy`, `normal` or `hard`.

4. Make your change, then run the same command with `--tag after`.
5. Compare the two `*.summary.txt` files in `benchmarks/results/`.

Keep everything else identical between runs: machine, database, Gemini key, set, PDF, `--count`, `--level` and `--requests`.

## Output

Written to `benchmarks/results/`:

- `*.csv`: timing for each request
- `*.summary.txt`: avg, p50, p95, min, max and success count
