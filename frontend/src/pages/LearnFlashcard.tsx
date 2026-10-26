import { useEffect, useMemo, useState } from "react";
import { ArrowLeft } from "lucide-react";
import { Link, useLocation, useParams } from "react-router-dom";
import FinalResultModal from "../components/FinalResultModal";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { useTranslation } from "react-i18next";
import { errorMessage, isAbortError } from "../error";
import { EmptyState, ErrorState, SkeletonGrid } from "../components/PageState";

type Flashcard = { id: string; front: string; back: string; interval_hours: number; ef: number; repetitions: number; srsType: string};
type ApiFlashcard = { id?: string | number; front?: string; back?: string; interval_hours: number; ef: number; repetitions: number; srsType: string};

// map API → UI
function mapCard(c: ApiFlashcard, i: number): Flashcard {
  return { id: String(c.id ?? i), front: c.front ?? "", back: c.back ?? "" , interval_hours: c.interval_hours, ef: c.ef, repetitions: c.repetitions, srsType: c.srsType};
}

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

export default function LearnFlashcard() {
  const { setId } = useParams<{ setId: string }>();

  const location = useLocation();
  const state = location.state as { cards?: Flashcard[]; deckTitle?: string } | undefined;

  const [cards, setCards] = useState<Flashcard[] | null>(
    state?.cards ? filterLearnAndDue(state.cards) : null
  );
    const [deckTitle, setDeckTitle] = useState<string>(state?.deckTitle ?? "Flashcard Deck");


  const [loading, setLoading] = useState(true);
  const [err, setErr] = useState<string | null>(null);

  // session UI state
  const [index, setIndex] = useState(0);
  const [revealed, setRevealed] = useState(false);
  const [showResults, setShowResults] = useState(false);

  const { t } = useTranslation();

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
        if (!res.ok) throw new Error(await res.text());

        const data = await res.json();
        const arr: Flashcard[] = Array.isArray(data)
          ? data.map(mapCard)
          : (data.cards ?? []).map(mapCard);
        setCards(filterLearnAndDue(arr));
        setDeckTitle(data.title ?? "Flashcard Deck");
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
      const label = [(t("study.label.again")),(t("study.label.hard")),(t("study.label.good")),(t("study.label.easy"))][grade-1] ?? `Grade ${grade}`;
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
    return cards.filter(c => c.srsType === "newC" || c.srsType === "learn" || c.srsType === "due");
  }

  async function handleGrade(grade: number) {
    if (!card) return;

    handleNext();

    await fetchWithAuth(`${API_BASE_URL}/flashcard/SRS/update/${card.id}`, {
      method: "POST",
      body: JSON.stringify({
        grade,
        ef: card.ef,
        interval_hours: card.interval_hours,
        repetitions: card.repetitions,
      }),
    })
  }

  // --- render states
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

  if (!cards || cards.length === 0 || !card) {
    return (
      <div className="mx-auto w-full">
        <Header deckTitle={deckTitle} setId={setId || ""} total={0} index={0} progressPct={0} />
        <EmptyState title="No cards found for this deck." />
      </div>
    );
  }

  return (
    <div className="mx-auto w-full">
      <Header
        deckTitle={deckTitle}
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
        <h2 className="mb-4 text-xl font-bold text-slate-950 md:text-2xl">{(t("set.card"))} {index + 1}</h2>

        {/* card body */}
        <div className="min-h-[160px] space-y-4 rounded-xl border border-slate-200 bg-white p-6 md:p-10">
          <div className="whitespace-pre-wrap text-lg font-bold text-slate-900">{card.front}</div>
          {revealed && (
            <div className="whitespace-pre-wrap rounded-xl bg-emerald-50 px-4 py-3 text-lg font-medium text-emerald-900">{card.back}</div>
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
              {(t("study.answer"))}
            </button>
            </div>
          ) : (
            <div className="grid grid-cols-2 gap-2 sm:grid-cols-4">
              {gradeButtons.map((btn) => (
                <button
                  key={btn.grade}
                  type="button"
                  onClick={() => handleGrade(btn.grade)}
                  className="rounded-xl border border-slate-200 bg-white px-2 py-3 text-sm font-semibold text-slate-700 transition-colors hover:border-emerald-300 hover:bg-emerald-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600"
                  title={`Grade ${btn.grade}`}
                >
                  {btn.label} <span className="ml-1 text-xs font-medium text-slate-500">({btn.intervalText})</span>
                </button>
              ))}
            </div>
          )}
        </div>
      </div>
    </div>
  );
}

// shared header (same look as MCQ)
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
          <p className="text-sm text-slate-500">{total > 0 ? `${total} cards` : "—"}</p>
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
