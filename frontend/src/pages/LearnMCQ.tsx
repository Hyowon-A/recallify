import { useEffect, useMemo, useState } from "react";
import { Check, X } from "lucide-react";
import { useLocation, useNavigate, useParams } from "react-router-dom";
import { useQueryClient } from "@tanstack/react-query";
import FinalResultModal from "../components/FinalResultModal";
import StudyExitGuard from "../components/StudyExitGuard";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, isAbortError, responseError } from "../error";
import { EmptyState, ErrorState, PageSkeleton, SkeletonGrid } from "../components/PageState";
import StudyHeader from "../components/StudyHeader";
import { estimateNextInterval, gradesForMcqAnswer, isStudyableSrsState } from "../srs";

type Option = { id: string; option: string; correct?: boolean; explanation?: string,};
type Question = { id: string; question: string; options: Option[]; explanation?: string; interval_hours: number; ef: number; repetitions: number; srsType: string};

type ApiOption = { id?: string; option?: string; correct?: boolean; explanation?: string };
type ApiMcq = { id: string | number; question?: string; prompt?: string; options?: ApiOption[]; explanation?: string; interval_hours: number; ef: number; repetitions: number; srsType: string};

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
  const queryClient = useQueryClient();
  const refreshSet = () => {
    queryClient.invalidateQueries({ queryKey: ["set", setId], refetchType: "all" });
    queryClient.invalidateQueries({ queryKey: ["folderSets"] });
  };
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
          const msg = await responseError(res);
          throw new Error(msg || "Failed to load set");
        }

        const data = await res.json();

        const questions: Question[] = (Array.isArray(data) ? data : data.mcqs ?? []).map(mapQuestion);
        setDeckTitle(data.title ?? "MCQ set");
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
      const label = [("Again"),("Hard"),("Good"),("Easy")][grade-1] ?? `Grade ${grade}`;
      const intervalText = estimateNextInterval(grade, q.ef, q.repetitions, q.interval_hours);
      return { grade, label, intervalText };
    });

    const allowedGrades = gradesForMcqAnswer(isCorrect);
    return allButtons.filter((button) => allowedGrades.includes(button.grade));
  }, [q, revealed, selected, correctId]);

  // --- Keyboard shortcuts: 1..4 select, Enter to submit/next
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (!q) return;
      if (["1", "2", "3", "4"].includes(e.key)) {
        if (!revealed) {
          const i = Number(e.key) - 1;
          if (q.options[i]) setSelected(q.options[i].id);
        } else if (gradeButtons.some((button) => button.grade === Number(e.key))) {
          handleGrade(Number(e.key));
        }
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [q, revealed, selected, gradeButtons]);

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
          console.error("Failed to store score:", await responseError(res));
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
    if (!q || !questions) return;
    const isLast = index + 1 >= questions.length;

    try {
      await Promise.all([
        handleNext(), // on the last question this also saves the score
        fetchWithAuth(`${API_BASE_URL}/mcq/SRS/update/${q.id}`, {
          method: "POST",
          body: JSON.stringify({ grade }),
        }),
      ]);
    } finally {
      // Refresh the set while the results dialog is up, so "Back to set" shows new counts and score.
      if (isLast) refreshSet();
    }
  }

  function filterLearnAndDue(questions: Question[]): Question[] {
    return questions.filter(q => isStudyableSrsState(q.srsType));
  }

  const base =
    "flex w-full items-center justify-between gap-3 rounded-xl border px-5 py-4 text-left text-base font-medium transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600";
  const styleFor = (id: string) => {
    if (!revealed)
      return selected === id
        ? `${base} border-accent-400 bg-accent-50 text-accent-900`
        : `${base} border-ink-200 text-ink-700 hover:border-accent-300 hover:bg-accent-50/50`;
    if (id === correctId) return `${base} border-accent-400 bg-accent-50 text-accent-900`;
    if (id === selected && id !== correctId)
      return `${base} border-ink-950 bg-ink-100 text-ink-950 line-through decoration-2`;
    return `${base} border-ink-200 text-ink-500`;
  };

  // --- Render
  if (loading) {
    return (
      <PageSkeleton>
        <SkeletonGrid count={2} />
      </PageSkeleton>
    );
  }

  if (err) {
    return (
      <div className="mx-auto w-full">
        <StudyHeader unit="question" title={deckTitle || "MCQ set"} setId={setId || ""} total={0} index={0} progressPct={0} />
        <ErrorState message={err} />
      </div>
    );
  }

  if (!questions || questions.length === 0 || !q) {
    return (
      <div className="mx-auto w-full">
        <StudyHeader unit="question" title={deckTitle || "MCQ set"} setId={setId || ""} total={0} index={0} progressPct={0} />
        <EmptyState title="Nothing to review right now" body="Questions come back here when they're due." />
      </div>
    );
  }

  return (
    <div className="mx-auto w-full">
      <StudyExitGuard active={!showResults && Boolean(q)} />
      <StudyHeader unit="question" title={deckTitle || "MCQ set"}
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
        <h2 className="mb-6 text-xl font-bold text-ink-950 md:text-2xl">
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
              Submit
            </button>
          )}
        </div>

        {revealed && q && (
          <div className="mt-4 space-y-3">
            {/* Correct answer explanation */}
            <div className="rounded-xl border border-accent-200 bg-accent-50 p-4 text-sm text-ink-800">
              <div className="mb-1 flex items-center gap-2 font-bold text-accent-800">
                <Check aria-hidden className="h-4 w-4" />
                Correct answer
              </div>
              <div>
                <span className="font-semibold">{q.options.find(o => o.correct)?.id}.</span>{" "}
                {q.options.find(o => o.correct)?.option}
              </div>
              <div className="mt-2 text-accent-900">
                {q.options.find(o => o.correct)?.explanation || q.explanation || "This is the correct choice."}
              </div>
            </div>

            {/* Wrong choice explanation (only if user picked incorrectly) */}
            {selected && selected !== correctId && (
              <div className="rounded-xl border border-ink-300 bg-ink-100 p-4 text-sm text-ink-800">
                <div className="mb-1 flex items-center gap-2 font-bold text-ink-950">
                  <X aria-hidden className="h-4 w-4" />
                  Your answer
                </div>
                <div>
                  <span className="font-semibold">{q.options.find(o => o.id === selected)?.id}.</span>{" "}
                  {q.options.find(o => o.id === selected)?.option}
                </div>
                <div className="mt-2 text-ink-950">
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
                className="rounded-xl border border-ink-200 bg-paper px-2 py-3 text-sm font-semibold text-ink-700 transition-colors hover:border-accent-300 hover:bg-accent-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
              >
                {btn.label} <span className="ml-1 text-xs font-medium text-ink-500">({btn.intervalText})</span>
              </button>
            ))}
          </div>
        )}
      </div>
    </div>
  );
}
