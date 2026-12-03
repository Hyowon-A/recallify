import { useEffect, useMemo, useState } from "react";
import { useLocation, useParams } from "react-router-dom";
import { useQueryClient } from "@tanstack/react-query";
import FinalResultModal from "../components/FinalResultModal";
import StudyExitGuard from "../components/StudyExitGuard";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, isAbortError, responseError } from "../error";
import { EmptyState, ErrorState, PageSkeleton, SkeletonGrid } from "../components/PageState";
import StudyHeader from "../components/StudyHeader";
import { estimateNextInterval, isStudyableSrsState } from "../srs";

type Flashcard = { id: string; front: string; back: string; interval_hours: number; ef: number; repetitions: number; srsType: string};
type ApiFlashcard = { id?: string | number; front?: string; back?: string; interval_hours: number; ef: number; repetitions: number; srsType: string};

// map API → UI
function mapCard(c: ApiFlashcard, i: number): Flashcard {
  return { id: String(c.id ?? i), front: c.front ?? "", back: c.back ?? "" , interval_hours: c.interval_hours, ef: c.ef, repetitions: c.repetitions, srsType: c.srsType};
}

export default function LearnFlashcard() {
  const { setId } = useParams<{ setId: string }>();
  const queryClient = useQueryClient();
  const refreshSet = () => {
    queryClient.invalidateQueries({ queryKey: ["set", setId], refetchType: "all" });
    queryClient.invalidateQueries({ queryKey: ["folderSets"] });
  };

  const location = useLocation();
  const state = location.state as { cards?: Flashcard[]; deckTitle?: string } | undefined;

  const [cards, setCards] = useState<Flashcard[] | null>(
    state?.cards ? filterLearnAndDue(state.cards) : null
  );
    const [deckTitle, setDeckTitle] = useState<string>(state?.deckTitle ?? "Flashcard set");


  const [loading, setLoading] = useState(true);
  const [err, setErr] = useState<string | null>(null);

  // session UI state
  const [index, setIndex] = useState(0);
  const [revealed, setRevealed] = useState(false);
  const [showResults, setShowResults] = useState(false);

  // load from API if state missing
  useEffect(() => {
    if (cards || !setId) {
      setLoading(false);
      return;
    }
    const ctl = new AbortController();

    async function run() {
      try {
        setLoading(true);
        setErr(null);
        setCards(null);
        setIndex(0);
        setRevealed(false);

        const res = await fetchWithAuth(`${API_BASE_URL}/flashcard/get/${setId}`, {
          signal: ctl.signal,
        });
        if (!res.ok) throw new Error(await responseError(res));

        const data = await res.json();
        const arr: Flashcard[] = Array.isArray(data)
          ? data.map(mapCard)
          : (data.cards ?? []).map(mapCard);
        setCards(filterLearnAndDue(arr));
        setDeckTitle(data.title ?? "Flashcard set");
      } catch (e: unknown) {
        if (!isAbortError(e)) setErr(errorMessage(e, "Network error"));
      } finally {
        setLoading(false);
      }
    }

    run();
    return () => ctl.abort();
  }, [setId]); // same pattern as MCQ

  // derived
  const total = cards?.length ?? 0;
  const card = cards?.[index];

  const gradeButtons = useMemo(() => {
    if (!card || !revealed) return [];

    return [1, 2, 3, 4].map((grade) => {
      const label = [("Again"),("Hard"),("Good"),("Easy")][grade-1] ?? `Grade ${grade}`;
      const intervalText = estimateNextInterval(grade, card.ef, card.repetitions, card.interval_hours);
      return { grade, label, intervalText };
    });
  }, [card, revealed]);

  const progressPct = total > 0 ? Math.round((index / total) * 100) : 0;

  // keyboard: Space flip; 1 = knew; 2 = unsure; Enter = next if revealed
  useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
      if (!card) return;
      if (e.key === " " && !revealed) {
        e.preventDefault();
        setRevealed(true);
      } else if (e.key === "1" && revealed) {
        handleGrade(1);
      } else if (e.key === "2" && revealed) {
        handleGrade(2);
      } else if (e.key === "3" && revealed) {
        handleGrade(3);
      } else if (e.key === "4" && revealed) {
        handleGrade(4);
      }
    };
    window.addEventListener("keydown", onKey);
    return () => window.removeEventListener("keydown", onKey);
  }, [card, revealed]);

  function handleFlip() {
    if (!revealed) setRevealed(true);
  }

  function handleNext() {
    if (!cards) return;
    if (index + 1 >= cards.length) {
      setShowResults(true);
      return;
    }
    setIndex((i) => i + 1);
    setRevealed(false);
  }

  function filterLearnAndDue(cards: Flashcard[]): Flashcard[] {
    return cards.filter(c => isStudyableSrsState(c.srsType));
  }

  async function handleGrade(grade: number) {
    if (!card || !cards) return;
    const isLast = index + 1 >= cards.length;

    handleNext();

    try {
      await fetchWithAuth(`${API_BASE_URL}/flashcard/SRS/update/${card.id}`, {
        method: "POST",
        body: JSON.stringify({ grade }),
      });
    } finally {
      // Refresh the set while the results dialog is up, so "Back to set" shows new counts.
      if (isLast) refreshSet();
    }
  }

  // --- render states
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
        <StudyHeader unit="card" title={deckTitle} setId={setId || ""} total={0} index={0} progressPct={0} />
        <ErrorState message={err} />
      </div>
    );
  }

  if (!cards || cards.length === 0 || !card) {
    return (
      <div className="mx-auto w-full">
        <StudyHeader unit="card" title={deckTitle} setId={setId || ""} total={0} index={0} progressPct={0} />
        <EmptyState title="Nothing to review right now" body="Cards come back here when they're due." />
      </div>
    );
  }

  return (
    <div className="mx-auto w-full">
      <StudyExitGuard active={!showResults && Boolean(card)} />
      <StudyHeader unit="card" title={deckTitle}
        setId={setId || ""}
        total={cards.length}
        index={index}
        progressPct={progressPct}
      />

      <FinalResultModal
        mode="FLASHCARD"
        correct={0}
        total={cards.length}
        open={showResults}
      />

      <div className="surface-card rounded-2xl p-6 md:p-8">
        <h2 className="mb-4 text-xl font-bold text-ink-950 md:text-2xl">Card {index + 1}</h2>

        {/* card body */}
        <div className="min-h-[160px] space-y-4 rounded-xl border border-ink-200 bg-paper p-6 md:p-10">
          <div className="whitespace-pre-wrap text-lg font-bold text-ink-900">{card.front}</div>
          {revealed && (
            <div className="whitespace-pre-wrap rounded-xl bg-accent-50 px-4 py-3 text-lg font-medium text-accent-900">{card.back}</div>
          )}
        </div>

        {/* controls */}
        <div className="mt-6">
          {!revealed ? (
            <div className="flex justify-end">
            <button
              type="button"
              onClick={handleFlip}
              className="btn-primary"
            >
              Show answer (Space)
            </button>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
              {gradeButtons.map((btn) => (
                <button
                  key={btn.grade}
                  type="button"
                  onClick={() => handleGrade(btn.grade)}
                  className="rounded-xl border border-ink-200 bg-paper px-2 py-3 text-sm font-semibold text-ink-700 transition-colors hover:border-accent-300 hover:bg-accent-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
                  title={`Grade ${btn.grade}`}
                >
                  {btn.label} <span className="ml-1 text-xs font-medium text-ink-500">({btn.intervalText})</span>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}
