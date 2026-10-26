import { useEffect, useMemo, useState } from "react";
import { ArrowLeft, Check, X } from "lucide-react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import FinalResultModal from "../components/FinalResultModal";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { useTranslation } from "react-i18next";
import { errorMessage, isAbortError } from "../error";
import { EmptyState, ErrorState, SkeletonGrid } from "../components/PageState";

type Option = { id: string; option: string; correct?: boolean; explanation?: string,};
type Question = { id: string; question: string; options: Option[]; explanation?: string; interval_hours: number; ef: number; repetitions: number; srsType: string};

type ApiOption = { id?: string; option?: string; correct?: boolean; explanation?: string };
type ApiMcq = { id: string | number; question?: string; prompt?: string; options?: ApiOption[]; explanation?: string; interval_hours: number; ef: number; repetitions: number; srsType: string};

function estimateNextInterval(grade: number, ef: number, rep: number, interval: number): string {
  let nextReps = rep;
  let nextEf = ef;
  let nextInterval = 0;

  if (grade < 2) {
    // Forgot
    if (rep === 0) {
      nextInterval = 1;
    } else {
      nextInterval = 24; // reset to 1 day
    }
    nextReps = 0;
    nextEf = Math.max(1.3, ef - 0.2); // drop EF
  } else {
    // Remembered
    nextReps += 1;

    if (nextReps === 1) {
      if (grade === 2) nextInterval = 12;
      else if (grade === 3) nextInterval = 24;
      else if (grade === 4) nextInterval = 48;
    } else if (nextReps === 2) {
      if (grade === 2) nextInterval = 72;
      else if (grade === 3) nextInterval = 144;
      else if (grade === 4) nextInterval = 288;
    } else {
      nextInterval = interval * nextEf;
      if (grade === 2) {
        nextInterval *= 0.8; // hard review skips EF
      } else if (grade === 4) {
        nextInterval *= 1.3; // easy bonus
      }
    }

    // EF update (only if ≥ 3)
    nextEf = ef + (0.1 - (5 - grade) * (0.08 + (5 - grade) * 0.02));
    nextEf = Math.max(1.3, nextEf);
  }

  nextInterval = Math.min(nextInterval, 1440); // 60 days max
  return formatInterval(nextInterval);
}

function formatInterval(hours: number): string {
  if (hours < 1) {
    return `${Math.round(hours * 60)}m`;
  }
  if (hours < 24) {
    return `${hours.toFixed(1)}h`;
  }

  const days = hours / 24;
  if (days < 30) {
    return `${days.toFixed(1)}d`;
  }

  return `${(days / 30).toFixed(1)}mo`;
}

// small helper to map API → UI
function mapQuestion(q: ApiMcq, qIdx: number): Question {
  return {
    id: String(q.id ?? qIdx),
    question: q.question ?? "",
    explanation: q.explanation ?? "",
    options: (q.options ?? []).map((o) => ({
      id: o.id ?? "",
      option: o.option ?? "",
      correct: Boolean(o.correct),
      explanation: o.explanation ?? "",
    })),
    interval_hours: q.interval_hours,
    ef: q.ef,
    repetitions: q.repetitions,
    srsType: q.srsType,
  };
}

export default function LearnMCQ() {

  const { setId } = useParams<{ setId: string }>();
  const nav = useNavigate();

  const location = useLocation();
  const state = location.state as { questions: Question[]; deckTitle: string } | undefined;
  const [questions, setQuestions] = useState<Question[] | null>(
    state?.questions ? filterLearnAndDue(state.questions) : null);
  const [deckTitle, setDeckTitle] = useState<string>(state?.deckTitle ?? "");

  const [loading, setLoading] = useState(true);
  const [err, setErr] = useState<string | null>(null);

  // quiz UI state
  const [index, setIndex] = useState(0);
  const [selected, setSelected] = useState<string | null>(null);
  const [revealed, setRevealed] = useState(false);
  const [score, setScore] = useState(0);

  const [showResults, setShowResults] = useState(false);

  const { t } = useTranslation();

  useEffect(() => {
    if (questions || !setId) {
      setLoading(false);
      return;
    }

    const ctl = new AbortController();

    async function run() {
      setLoading(true);
      setErr(null);
      setQuestions(null);
      setIndex(0);
      setSelected(null);
      setRevealed(false);
      setScore(0);

      try {
        const res = await fetchWithAuth(`${API_BASE_URL}/mcq/get/${setId}`, {
          signal: ctl.signal,
        })

        if (!res.ok) {
          const msg = await res.text();
          throw new Error(msg || "Failed to load deck");
        }

        const data = await res.json();

        const questions: Question[] = (Array.isArray(data) ? data : data.mcqs ?? []).map(mapQuestion);
        setDeckTitle(data.title ?? "MCQ Deck");
        setQuestions(filterLearnAndDue(questions));

      } catch (e: unknown) {
        if (!isAbortError(e)) setErr(errorMessage(e, "Network error"));
      } finally {
        setLoading(false);
      }
    }

    run();
    return () => ctl.abort();
  }, [setId, nav]);

  // --- Derived data
  const q = questions?.[index];
  const total = questions?.length ?? 0;
  const progressPct = total > 0 ? Math.round((index / total) * 100) : 0;

  const correctId = useMemo(
    () => (q?.options.find((o) => o.correct)?.id ?? ""),
    [q]
  );

  const gradeButtons = useMemo(() => {
    if (!q || !revealed) return [];

    const isCorrect = selected === correctId;

    const allButtons = [1, 2, 3, 4].map((grade) => {
      const label = [(t("study.label.again")),(t("study.label.hard")),(t("study.label.good")),(t("study.label.easy"))][grade-1] ?? `Grade ${grade}`;
      const intervalText = estimateNextInterval(grade, q.ef, q.repetitions, q.interval_hours);
      return { grade, label, intervalText };
    });

    if (isCorrect) {
      // correct → only Good/Easy
      return allButtons.filter((b) => b.grade >= 3);
    } else {
      // incorrect → only Again/Hard
      return allButtons.filter((b) => b.grade <= 2);
    }
  }, [q, revealed, selected, correctId]);

  // --- Keyboard shortcuts: 1..4 select, Enter to submit/next
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (!q) return;
      if (["1", "2", "3", "4"].includes(e.key)) {
        if (!revealed) {
          const i = Number(e.key) - 1;
          if (q.options[i]) setSelected(q.options[i].id);
        } else {
          handleGrade(Number(e.key));
        }
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [q, revealed, selected]);

  // --- Handlers
  function handleSubmit() {
    if (!q || !selected) return;
    if (selected === correctId) setScore((s) => s + 1);
    setRevealed(true);
  }

  async function handleNext() {
    if (!questions) return;
    if (index + 1 >= questions.length) {
      setShowResults(true);
      try {
        const res = await fetchWithAuth(`${API_BASE_URL}/score/store`, {
          method: "POST",
          body: JSON.stringify({
            setId: setId,
            score: score,
          }),
        });

        if (!res.ok) {
          console.error("Failed to store score:", await res.text());
        }
      } catch (err) {
        console.error("Error storing score:", err);
      }
      return;
    }
    setIndex((i) => i + 1);
    setSelected(null);
    setRevealed(false);
  }

  async function handleGrade(grade: number) {
    if (!q) return;

    handleNext();

    await fetchWithAuth(`${API_BASE_URL}/mcq/SRS/update/${q.id}`, {
      method: "POST",
      body: JSON.stringify({
        grade: grade,
        ef: q.ef,
        interval_hours: q.interval_hours,
        repetitions: q.repetitions,
      }),
    })
  }

  function filterLearnAndDue(questions: Question[]): Question[] {
    return questions.filter(q => q.srsType === "newC" || q.srsType === "learn" || q.srsType === "due");
  }

  const base =
    "flex w-full items-center justify-between gap-3 rounded-xl border px-5 py-4 text-left text-base font-medium transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600";
  const styleFor = (id: string) => {
    if (!revealed)
      return selected === id
        ? `${base} border-emerald-400 bg-emerald-50 text-emerald-900`
        : `${base} border-slate-200 text-slate-700 hover:border-emerald-300 hover:bg-emerald-50/50`;
    if (id === correctId) return `${base} border-emerald-400 bg-emerald-50 text-emerald-900`;
    if (id === selected && id !== correctId)
      return `${base} border-rose-300 bg-rose-50 text-rose-900`;
    return `${base} border-slate-200 text-slate-500`;
  };

  // --- Render
  if (loading) {
    return (
      <div className="mx-auto w-full">
        <Header deckTitle="Loading…" setId={setId || ""} total={0} index={0} progressPct={0} />
        <SkeletonGrid count={2} />
      </div>
    );
  }

  if (err) {
    return (
      <div className="mx-auto w-full">
        <Header deckTitle="Error" setId={setId || ""} total={0} index={0} progressPct={0} />
        <ErrorState message={err} />
      </div>
    );
  }

  if (!questions || questions.length === 0 || !q) {
    return (
      <div className="mx-auto w-full">
        <Header deckTitle={deckTitle || "MCQ Deck"} setId={setId || ""} total={0} index={0} progressPct={0} />
        <EmptyState title="No questions found for this deck." />
      </div>
    );
  }

  return (
    <div className="mx-auto w-full">
      <Header
        deckTitle={deckTitle || "MCQ Deck"}
        setId={setId || ""}
        total={questions.length}
        index={index}
        progressPct={progressPct}
      />

      <FinalResultModal
        mode = "MCQ"
        correct={score}
        total={questions.length}
        open={showResults}
      />

      <div className="surface-card rounded-2xl p-6 md:p-8">
        <h2 className="mb-6 text-xl font-bold text-slate-950 md:text-2xl">
          Q{index + 1}. {q.question}
        </h2>

        <div className="grid gap-3 md:grid-cols-2">
          {q.options.map((o) => (
            <button
              key={o.id}
              className={styleFor(o.id)}
              type="button"
              onClick={() => setSelected(o.id)}
              disabled={revealed}
            >
              <span>
                <span className="mr-3 font-bold">{o.id}.</span> {o.option}
              </span>
              {revealed && o.id === correctId && <Check aria-hidden className="h-4 w-4 shrink-0" />}
              {revealed && o.id === selected && o.id !== correctId && (
                <X aria-hidden className="h-4 w-4 shrink-0" />
              )}
            </button>
          ))}
        </div>

        <div className="mt-6 flex items-center justify-end gap-3">
          {!revealed && (
            <button
              type="button"
              onClick={handleSubmit}
              disabled={!selected}
              className="btn-primary"
            >
              {(t("study.submit"))}
            </button>
          )}
        </div>

        {revealed && q && (
          <div className="mt-4 space-y-3">
            {/* Correct answer explanation */}
            <div className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-slate-800">
              <div className="mb-1 flex items-center gap-2 font-bold text-emerald-800">
                <Check aria-hidden className="h-4 w-4" />
                Correct Answer
              </div>
              <div>
                <span className="font-semibold">{q.options.find(o => o.correct)?.id}.</span>{" "}
                {q.options.find(o => o.correct)?.option}
              </div>
              <div className="mt-2 text-emerald-900">
                {q.options.find(o => o.correct)?.explanation || q.explanation || "This is the correct choice."}
              </div>
            </div>

            {/* Wrong choice explanation (only if user picked incorrectly) */}
            {selected && selected !== correctId && (
              <div className="rounded-xl border border-rose-200 bg-rose-50 p-4 text-sm text-slate-800">
                <div className="mb-1 flex items-center gap-2 font-bold text-rose-800">
                  <X aria-hidden className="h-4 w-4" />
                  Your Answer
                </div>
                <div>
                  <span className="font-semibold">{q.options.find(o => o.id === selected)?.id}.</span>{" "}
                  {q.options.find(o => o.id === selected)?.option}
                </div>
                <div className="mt-2 text-rose-900">
                  {q.options.find(o => o.id === selected)?.explanation || "This option is incorrect."}
                </div>
              </div>
            )}
          </div>
        )}

        {revealed && gradeButtons.length > 0 && (
          <div className="mt-6 grid grid-cols-2 gap-2">
            {gradeButtons.map((btn) => (
              <button
                key={btn.grade}
                type="button"
                onClick={() => handleGrade(btn.grade)}
                className="rounded-xl border border-slate-200 bg-white px-2 py-3 text-sm font-semibold text-slate-700 transition-colors hover:border-emerald-300 hover:bg-emerald-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600"
              >
                {btn.label} <span className="ml-1 text-xs font-medium text-slate-500">({btn.intervalText})</span>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}

function Header({
  deckTitle,
  setId,
  total,
  index,
  progressPct,
}: {
  deckTitle: string;
  setId: string;
  total: number;
  index: number;
  progressPct: number;
}) {
  const { t } = useTranslation();
  return (
    <>
      <div className="mb-4 flex items-center gap-3">
        <Link
          to={`/sets/${setId}`}
          className="btn-ghost shrink-0 !px-4"
        >
          <ArrowLeft aria-hidden className="h-4 w-4" />
          {(t("set.backButton"))}
        </Link>
        <div className="min-w-0">
          <h1 className="page-title !text-2xl md:!text-3xl">{deckTitle}</h1>
          <p className="text-sm text-slate-500">{total > 0 ? `${total} questions` : "—"}</p>
        </div>
      </div>

      <div className="mb-5 flex items-center gap-3">
        <div
          role="progressbar"
          aria-label={deckTitle}
          aria-valuemin={0}
          aria-valuemax={total}
          aria-valuenow={index}
          className="h-2 w-full rounded-full bg-slate-200"
        >
          <div
            className="h-full rounded-full bg-emerald-500"
            style={{ width: `${progressPct}%` }}
          />
        </div>
        <div className="w-24 text-right text-sm font-semibold text-slate-600">
          {total > 0 ? `${index} / ${total}` : ""}
        </div>
      </div>
    </>
  );
}
