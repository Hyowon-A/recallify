import { useEffect, useState } from "react";
import {
  ArrowRight,
  Check,
  FileText,
  LoaderCircle,
  RotateCcw,
  Sparkles,
  X,
} from "lucide-react";

import { READINESS_URL } from "../config";

type Props = { onGetStarted: () => void };

const focusRing =
  "focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600";

function ServerStatus() {
  const [phase, setPhase] = useState<"hidden" | "waking" | "failed">("hidden");
  const [attempt, setAttempt] = useState(0);

  useEffect(() => {
    const controller = new AbortController();
    const { signal } = controller;
    const show = window.setTimeout(() => setPhase("waking"), 2_000);
    const deadline = window.setTimeout(() => {
      stop();
      setPhase("failed");
    }, 180_000); // a free Render instance can take minutes to boot

    async function check() {
      try {
        const response = await fetch(READINESS_URL, { signal, cache: "no-store" });
        // A cold host can return a loading page with HTTP 200.
        if (response.ok && (await response.json())?.status === "UP") {
          if (!signal.aborted) {
            stop();
            setPhase("hidden");
          }
          return;
        }
      } catch {
        // Network failures and non-JSON startup responses can be temporary.
      }
      if (!signal.aborted) next = window.setTimeout(check, 5_000);
    }

    // Defer once so StrictMode's initial cleanup cancels the duplicate request.
    let next = window.setTimeout(check, 0);
    function stop() {
      window.clearTimeout(next);
      window.clearTimeout(show);
      window.clearTimeout(deadline);
      controller.abort();
    }
    return stop;
  }, [attempt]);

  return (
    <div className="mt-3 flex min-h-6 flex-wrap items-center justify-center gap-2 text-sm text-ink-600">
      <div role="status" className="flex items-center gap-2">
        {phase === "waking" && (
          <>
            <LoaderCircle aria-hidden className="h-4 w-4 motion-safe:animate-spin" />
            Starting the server. This can take a few minutes.
          </>
        )}
        {phase === "failed" && "The server isn’t responding. Check your connection and try again."}
      </div>
      {/* Stays mounted, and aria-disabled rather than disabled, so a retry keeps keyboard focus. */}
      {(phase === "failed" || (phase === "waking" && attempt > 0)) && (
        <button
          type="button"
          aria-disabled={phase === "waking"}
          className={`font-semibold text-accent-600 underline aria-disabled:cursor-default aria-disabled:opacity-50 ${focusRing}`}
          onClick={() => {
            if (phase === "waking") return;
            setPhase("waking");
            setAttempt((value) => value + 1);
          }}
        >
          Retry
        </button>
      )}
    </div>
  );
}

function Demo() {
  const [mode, setMode] = useState<"mcq" | "card">("mcq");
  const [picked, setPicked] = useState<number | null>(null);
  const [revealed, setRevealed] = useState(false);
  const [graded, setGraded] = useState(false);
  const options = ["The item added first", "The item added most recently", "The smallest item", "A random item"];
  const correct = 1;
  const grades = ["Again", "Hard", "Good", "Easy"];

  const reset = () => {
    setPicked(null);
    setRevealed(false);
    setGraded(false);
  };

  return (
    <div className="surface-card mx-auto grid max-w-5xl grid-cols-1 items-stretch gap-3 rounded-2xl p-3 md:grid-cols-[0.85fr_auto_1.15fr]">
      {/* Source PDF */}
      <div className="rounded-xl border border-ink-200 bg-paper p-5 text-left">
        <div className="flex items-center justify-between text-xs font-semibold text-ink-500">
          <span className="flex items-center gap-2">
            <FileText aria-hidden className="h-4 w-4 text-ink-600" />
            Lecture 4 · Data structures.pdf
          </span>
          <span>p. 3</span>
        </div>
        <div aria-hidden className="mt-5 space-y-2.5">
          <div className="h-2.5 w-2/3 rounded-full bg-ink-200" />
          <div className="h-2 w-full rounded-full bg-ink-100" />
          <div className="h-2 w-11/12 rounded-full bg-ink-100" />
        </div>
        <p className="my-4 rounded-xl bg-accent-200/70 px-2 py-1.5 text-sm font-medium leading-6 text-ink-800">
          A stack removes the most recently added item first: last in, first out (LIFO).
        </p>
        <div aria-hidden className="hidden space-y-2.5 sm:block">
          <div className="h-2 w-full rounded-full bg-ink-100" />
          <div className="h-2 w-4/5 rounded-full bg-ink-100" />
          <div className="h-2 w-11/12 rounded-full bg-ink-100" />
          <div className="h-2 w-3/5 rounded-full bg-ink-100" />
        </div>
      </div>

      <div aria-hidden className="grid place-items-center">
        <span className="grid h-10 w-10 rotate-90 place-items-center rounded-full bg-ink-900 text-paper md:rotate-0">
          <ArrowRight className="h-4 w-4" />
        </span>
      </div>

      {/* Generated output */}
      <div className="rounded-xl bg-accent-50 p-5 text-left">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <p className="flex items-center gap-2 text-sm font-semibold text-accent-800">
            <Sparkles aria-hidden className="h-4 w-4" />
            Generated
          </p>
          <div className="flex rounded-full bg-paper p-1 text-sm font-semibold ring-1 ring-ink-200">
            {(["mcq", "card"] as const).map((m) => (
              <button
                key={m}
                type="button"
                aria-pressed={mode === m}
                onClick={() => {
                  setMode(m);
                  reset();
                }}
                className={`rounded-full px-4 py-2.5 transition-colors ${focusRing} ${
                  mode === m ? "bg-ink-900 text-paper" : "text-ink-600 hover:text-ink-900"
                }`}
              >
                {m === "mcq" ? "MCQ" : "Flashcard"}
              </button>
            ))}
          </div>
        </div>

        <div className="mt-4 rounded-xl bg-paper p-5 ring-1 ring-ink-200">
          <p className="text-lg font-bold leading-snug text-ink-900">Which item does a stack remove first?</p>

          {mode === "mcq" ? (
            <div className="mt-4 space-y-2.5">
              {options.map((label, i) => {
                const state =
                  picked === null ? "idle" : i === correct ? "right" : i === picked ? "wrong" : "dim";
                return (
                  <button
                    key={label}
                    type="button"
                    disabled={picked !== null}
                    onClick={() => setPicked(i)}
                    className={`flex w-full items-center justify-between gap-3 rounded-xl border px-4 py-3 text-left text-sm font-medium transition-colors ${focusRing} ${
                      state === "right"
                        ? "border-accent-400 bg-accent-50 text-accent-900"
                        : state === "wrong"
                          ? "border-ink-950 bg-ink-100 text-ink-950 line-through decoration-2"
                          : state === "dim"
                            ? "border-ink-200 text-ink-500"
                            : "border-ink-200 text-ink-700 hover:border-accent-300 hover:bg-accent-50/50"
                    }`}
                  >
                    {label}
                    {state === "right" && <Check aria-hidden className="h-4 w-4 shrink-0" />}
                    {state === "wrong" && <X aria-hidden className="h-4 w-4 shrink-0" />}
                  </button>
                );
              })}
            </div>
          ) : revealed ? (
            <div className="mt-4">
              <p className="rounded-xl bg-accent-50 px-4 py-3 text-sm font-medium leading-6 text-accent-900">
                The item added most recently. Stacks are last in, first out (LIFO).
              </p>
              <div className="mt-4 grid grid-cols-4 gap-2">
                {grades.map((g) => (
                  <button
                    key={g}
                    type="button"
                    disabled={graded}
                    onClick={() => setGraded(true)}
                    className={`rounded-xl border border-ink-200 px-1 py-2.5 text-xs font-semibold text-ink-700 transition-colors hover:border-accent-300 hover:bg-accent-50 disabled:opacity-50 ${focusRing}`}
                  >
                    {g}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => setRevealed(true)}
              className={`mt-4 w-full rounded-xl border border-dashed border-ink-300 px-4 py-6 text-sm font-semibold text-ink-600 transition-colors hover:border-accent-400 hover:text-accent-800 ${focusRing}`}
            >
              Show answer
            </button>
          )}

          <div aria-live="polite" className="min-h-[2.75rem]">
            {(picked !== null || graded) && (
              <div className="mt-4 flex items-center justify-between gap-3">
                <p className="text-sm font-medium text-ink-700">
                  {graded
                    ? "Scheduled. It comes back just before you'd forget it."
                    : picked === correct
                      ? "Correct."
                      : "Not quite. The right answer is marked."}
                </p>
                <button
                  type="button"
                  onClick={reset}
                  className={`flex shrink-0 items-center gap-1.5 rounded-full px-3 py-2 text-sm font-semibold text-accent-800 hover:bg-accent-50 ${focusRing}`}
                >
                  <RotateCcw aria-hidden className="h-3.5 w-3.5" />
                  Try again
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

export default function Landing({ onGetStarted }: Props) {
  const steps = [
    ["Add your notes", "Upload study notes or lecture material"],
    ["AI writes the questions", "Get MCQs and flashcards instantly"],
    ["Spaced repetition", "Review at the right time to remember longer"],
  ];
  const brandWord = (
    <span className="text-accent-600">Recallify</span>
  );

  return (
    <div className="space-y-16 pb-8 md:space-y-24">
      {/* Hero */}
      <section className="mx-auto max-w-6xl px-1 pt-4 text-center md:pt-10">
        <h1 className="mx-auto max-w-4xl text-balance text-[clamp(2.5rem,6.5vw,4.75rem)] font-bold leading-[1.02] tracking-[-0.035em] text-ink-950">
          Master Your Memory with {brandWord}
        </h1>
        <p className="mx-auto mt-6 max-w-2xl text-lg leading-8 text-ink-600">
          {"Turn your notes into study-ready "}
          <span className="font-semibold text-ink-900">MCQs and flashcards</span>
          , and remember them with space repetition.
        </p>
        <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
          <button
            onClick={onGetStarted}
            className="btn-primary group !px-7 !py-3.5 !text-base"
          >
            Get started
            <ArrowRight aria-hidden className="h-4 w-4 transition-transform motion-safe:group-hover:translate-x-0.5" />
          </button>
          <a
            href="#how"
            className="btn-ghost !px-7 !py-3.5 !text-base"
          >
            How it works
          </a>
        </div>
        <ServerStatus />
        <p className="mt-3 text-sm font-medium text-ink-500">Try it: this question was generated from the highlighted line.</p>
        <div className="mt-4">
          <Demo />
        </div>
      </section>

      {/* How it works */}
      <section id="how" className="mx-auto max-w-6xl scroll-mt-32 px-1">
        <h2 className="text-3xl font-bold tracking-[-0.02em] text-ink-950 md:text-4xl">How it works</h2>
        <ol className="mt-10 grid grid-cols-1 gap-8 sm:grid-cols-3 sm:gap-6">
          {steps.map(([title, body], i) => (
            <li key={i} className="relative">
              <div className="flex items-center gap-4">
                <span className="grid h-11 w-11 shrink-0 place-items-center rounded-full bg-accent-600 font-bold text-paper">
                  {i + 1}
                </span>
                {i < steps.length - 1 && <span aria-hidden className="hidden h-px flex-1 bg-accent-600/25 sm:block" />}
              </div>
              <h3 className="mt-5 text-lg font-bold tracking-tight text-ink-900">{title}</h3>
              <p className="mt-2 leading-7 text-ink-600">{body}</p>
            </li>
          ))}
        </ol>
      </section>

      {/* Closing CTA */}
      <section className="mx-auto flex max-w-6xl flex-col items-center gap-5 border-t border-ink-200 pt-16 text-center">
        <h2 className="text-balance text-3xl font-bold tracking-[-0.02em] text-ink-950 md:text-4xl">
          Your next lecture is already a study set.
        </h2>
        <p className="max-w-xl text-lg leading-8 text-ink-600">Upload a PDF, pick a format, and start reviewing.</p>
        <button onClick={onGetStarted} className="btn-primary !px-7 !py-3.5 !text-base">
          Get started
          <ArrowRight aria-hidden className="h-4 w-4" />
        </button>
      </section>
    </div>
  );
}
