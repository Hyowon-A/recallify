import { useEffect, useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { ArrowLeft, Copy, Pencil, Play, Trash2 } from "lucide-react";
import { FlashcardsPreview, QuestionsPreview } from "../components/SetPreview";
import { ErrorState, SkeletonGrid } from "../components/PageState";
import SetDeleteModal from "../components/SetDeleteModal";
import {
  LineChart,
  Line,
  XAxis,
  YAxis,
  CartesianGrid,
  Tooltip,
  ResponsiveContainer,
} from "recharts";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, isAbortError, responseError } from "../error";

type SetType = "MCQ" | "FLASHCARD";

type SetMeta = {
  id: string;
  title: string;
  count: number;
  isPublic?: boolean;
  type: SetType;
  isOwner: boolean;
  folderPublicId?: string;
  newC?: number;
  learn?: number;
  due?: number;
};
type ApiSetMeta = {
  id: string;
  title: string;
  count?: number;
  isPublic?: boolean;
  type: SetType;
  isOwner: boolean;
  folderPublicId?: string;
  newC?: number;
  learn?: number;
  due?: number;
};

type Option = {
  id: string;
  option: string;
  correct?: boolean;
  explanation?: string;
};
type Question = {
  id: string;
  question: string;
  options: Option[];
  explanation?: string;
  interval_hours: number;
  ef: number;
  repetitions: number;
  srsType: string;
};
type ApiOption = {
  id?: string;
  option?: string;
  text?: string;
  correct?: boolean;
  explanation?: string;
};
type ApiMcq = {
  id: string | number;
  question?: string;
  prompt?: string;
  options?: ApiOption[];
  explanation?: string;
  interval_hours: number;
  ef: number;
  repetitions: number;
  srsType: string;
};

type Flashcard = {
  id: string;
  front: string;
  back: string;
  interval_hours: number;
  ef: number;
  repetitions: number;
  srsType: string;
};
type ApiFlashcard = {
  id: string | number;
  front?: string;
  back?: string;
  interval_hours: number;
  ef: number;
  repetitions: number;
  srsType: string;
};

const mapMeta = (d: ApiSetMeta): SetMeta => ({
  id: String(d.id),
  title: d.title,
  count: Number(d.count ?? 0),
  isPublic: Boolean(d.isPublic ?? false),
  type: d.type,
  isOwner: d.isOwner,
  folderPublicId: d.folderPublicId,
  newC: d.newC,
  learn: d.learn,
  due: d.due,
});

const mapQuestion = (q: ApiMcq, idx: number): Question => ({
  id: String(q.id ?? idx),
  question: q.question ?? q.prompt ?? "",
  explanation: q.explanation ?? "",
  options: (q.options ?? []).map((o, i) => ({
    id: o.id ?? String.fromCharCode(65 + i),
    option: o.option ?? o.text ?? "",
    correct: !!o.correct,
    explanation: o.explanation ?? "",
  })),
  interval_hours: q.interval_hours,
  ef: q.ef,
  repetitions: q.repetitions,
  srsType: q.srsType,
});

const mapCard = (c: ApiFlashcard, idx: number): Flashcard => ({
  id: String(c.id ?? idx),
  front: c.front ?? "",
  back: c.back ?? "",
  interval_hours: c.interval_hours,
  ef: c.ef,
  repetitions: c.repetitions,
  srsType: c.srsType,
});

export default function Set() {
  const { setId } = useParams<{ setId: string }>();
  const nav = useNavigate();
  const location = useLocation();
  const passedMeta = (location.state as SetMeta | undefined) ?? undefined;

  const [meta, setMeta] = useState<SetMeta | null>(passedMeta ?? null);

  // Content states
  const [questions, setQuestions] = useState<Question[] | null>(null);
  const [cards, setCards] = useState<Flashcard[] | null>(null);

  const [loading, setLoading] = useState(true);
  const [err, setErr] = useState<string | null>(null);

  const [deleteOpen, setDeleteOpen] = useState(false);
  const [copyError, setCopyError] = useState<string | null>(null);
  const [deleting, setDeleting] = useState(false);

  const token = localStorage.getItem("token") ?? "";
  const [scores, setScores] = useState<{ score: number; takenAt: string }[]>(
    [],
  ); // MCQ only

  const handleDelete = async () => {
    if (!setId) return;
    setDeleting(true);
    try {
      const res = await fetchWithAuth(`${API_BASE_URL}/set/delete/${setId}`, {
        method: "DELETE",
      });
      if (!res.ok) {
        console.error("Set deletion failed", {
          setId,
          status: res.status,
          response: await responseError(res),
        });
        return;
      }
      nav(meta?.folderPublicId ? `/folders/${meta.folderPublicId}` : "/dashboard");
    } catch (e: unknown) {
      console.error("Set deletion request failed", { setId, error: e });
    } finally {
      setDeleting(false);
    }
  };

  // Refresh server-owned counts even when navigation state supplies cached metadata.
  useEffect(() => {
    if (!setId) return;
    const ctl = new AbortController();
    async function loadMeta() {
      try {
        setErr(null);
        const res = await fetchWithAuth(`${API_BASE_URL}/set/meta/${setId}`, {
          signal: ctl.signal,
        });
        if (!res.ok) throw new Error(await responseError(res));
        const data: ApiSetMeta = await res.json();
        setMeta(mapMeta(data));
      } catch (e: unknown) {
        if (!isAbortError(e))
          setErr(errorMessage(e, "Failed to load set info"));
      }
    }
    loadMeta();
    return () => ctl.abort();
  }, [setId, token]);

  useEffect(() => {
    if (meta?.id && setId !== meta.id) {
      nav(`/sets/${meta.id}`, { replace: true });
    }
  }, [meta?.id, setId, nav]);

  // Scores only for MCQ sets
  useEffect(() => {
    if (!setId || meta?.type !== "MCQ") return;
    let alive = true;
    (async () => {
      try {
        const res = await fetchWithAuth(
          `${API_BASE_URL}/score/get/${setId}`,
          {},
        );
        if (!res.ok) return;
        const data = await res.json();
        if (alive) setScores(data || []);
      } catch {
        /* ignore */
      }
    })();
    return () => {
      alive = false;
    };
  }, [setId, meta?.type, token]);

  // Fetch content (MCQs or Flashcards) after we know meta.type
  useEffect(() => {
    if (!setId || !meta?.type) return;
    const ctl = new AbortController();
    setLoading(true);

    async function loadContent() {
      setErr(null);
      try {
        if (meta?.type === "MCQ") {
          const res = await fetchWithAuth(`${API_BASE_URL}/mcq/get/${setId}`, {
            signal: ctl.signal,
          });
          if (!res.ok) throw new Error(await responseError(res));
          const data: ApiMcq[] | { mcqs: ApiMcq[] } = await res.json();
          const mcqs = Array.isArray(data) ? data : (data.mcqs ?? []);
          setQuestions(mcqs.map(mapQuestion));
          setCards(null);
          setLoading(false);
        } else {
          const res = await fetchWithAuth(
            `${API_BASE_URL}/flashcard/get/${setId}`,
            {
              signal: ctl.signal,
            },
          );
          if (!res.ok) throw new Error(await responseError(res));
          const data: ApiFlashcard[] | { cards: ApiFlashcard[] } =
            await res.json();
          const arr = Array.isArray(data) ? data : (data.cards ?? []);
          setCards(arr.map(mapCard));
          setQuestions(null);
          setLoading(false);
        }
      } catch (e: unknown) {
        if (!isAbortError(e)) setErr(errorMessage(e, "Failed to load content"));
      }
    }

    loadContent();
    return () => ctl.abort();
  }, [setId, meta?.type, token]);

  const startStudy = () => {
    if (!setId) return;
    if (meta?.type === "FLASHCARD") {
      nav(`/learn/Flashcard/${setId}`, {
        state: { mode: "flashcard", cards, deckTitle: meta?.title },
      });
    } else {
      nav(`/learn/MCQ/${setId}`, {
        state: { mode: "mcq", questions, deckTitle: meta?.title },
      });
    }
  };

  const editSet = () => {
    if (meta?.type === "FLASHCARD") {
      nav(`/sets/${setId}/Flashcard/edit`, { state: { meta, cards } });
    } else {
      nav(`/sets/${setId}/MCQ/edit`, { state: { meta, questions, cards } });
    }
  };

  const deleteSet = () => setDeleteOpen(true);

  async function handleCopy() {
    setCopyError(null);
    try {
      const res = await fetchWithAuth(`${API_BASE_URL}/set/copy/${setId}`, { method: "POST" });
      if (!res.ok) throw new Error(await responseError(res));
      nav("/dashboard");
    } catch (e: unknown) {
      setCopyError(errorMessage(e, "Couldn't save this set to your dashboard. Please try again."));
    }
  }

  if (!meta) {
    return (
      <div className="space-y-6 pb-8">
        {err ? (
          <ErrorState message={err} />
        ) : (
          <div aria-busy="true" className="space-y-6">
            <div className="h-24 rounded-2xl bg-ink-200/70 motion-safe:animate-pulse" />
            <div className="h-72 rounded-2xl bg-ink-200/70 motion-safe:animate-pulse" />
            <SkeletonGrid count={4} />
          </div>
        )}
      </div>
    );
  }

  if (loading) {
    return (
      <div className="space-y-6 pb-8">
        <MetaHeader meta={meta} />
        <SkeletonGrid count={4} />
      </div>
    );
  }

  if (err) {
    return (
      <div className="space-y-6 pb-8">
        <ErrorState message={err} />
      </div>
    );
  }

  const chartData = scores.slice(-5).map((s) => ({
    date: new Date(s.takenAt).toLocaleDateString("en-GB", {
      month: "short",
      day: "numeric",
    }),
    score: s.score,
  }));

  return (
    <div className="space-y-6 pb-8">
      <MetaHeader
        meta={meta}
        onStart={startStudy}
        onEdit={editSet}
        onDelete={deleteSet}
        onCopy={handleCopy}
      />

      {copyError && <ErrorState message={copyError} />}

      {/* Score chart only for MCQ */}
      {meta.type === "MCQ" && (
        <section className="surface-card rounded-2xl p-6">
          <h2 className="mb-4 text-lg font-bold text-ink-900">
            Score history (last 5 attempts)
          </h2>
          {scores.length > 0 ? (
            <>
              <p className="sr-only">
                Score history (last 5 attempts):{" "}
                {chartData.map((d) => `${d.date} ${d.score}`).join(", ")}
              </p>
              <div aria-hidden>
                <ResponsiveContainer width="100%" height={300}>
                  <LineChart
                    data={chartData}
                    margin={{ top: 20, right: 30, left: 10, bottom: 5 }}
                  >
                    <CartesianGrid stroke="rgb(var(--ink-200))" strokeDasharray="3 3" />
                    <XAxis dataKey="date" tick={{ fill: "rgb(var(--ink-600))" }} />
                    <YAxis allowDecimals={false} tick={{ fill: "rgb(var(--ink-600))" }} />
                    <Tooltip contentStyle={{ background: "rgb(var(--paper))", borderColor: "rgb(var(--ink-200))" }} />
                    <Line
                      type="monotone"
                      dataKey="score"
                      stroke="rgb(var(--accent-600))"
                      strokeWidth={3}
                      activeDot={{ r: 8 }}
                    />
                  </LineChart>
                </ResponsiveContainer>
              </div>
            </>
          ) : (
            <div className="text-sm text-ink-600">No attempts yet. Try this quiz to see progress here.</div>
          )}
        </section>
      )}

      {meta.type === "MCQ" && questions && (
        <QuestionsPreview questions={questions} />
      )}
      {meta.type === "FLASHCARD" && cards && (
        <FlashcardsPreview cards={cards} />
      )}

      <SetDeleteModal
        open={deleteOpen}
        itemName={`set "${meta.title}"`}
        loading={deleting}
        onDelete={handleDelete}
        onClose={() => setDeleteOpen(false)}
      />
    </div>
  );
}

function MetaHeader({
  meta,
  onStart,
  onEdit,
  onDelete,
  onCopy,
}: {
  meta: SetMeta;
  onStart?: () => void;
  onEdit?: () => void;
  onDelete?: () => void;
  onCopy?: () => void;
}) {

  const unit =
    meta.type === "FLASHCARD" ? "card" : "question";
  const startLabel =
    meta.type === "FLASHCARD" ? "Start review" : "Start quiz";
  return (
    <header className="space-y-3">
      <Link
        to={meta.folderPublicId ? `/folders/${meta.folderPublicId}` : "/dashboard"}
        className="back-link"
      >
        <ArrowLeft aria-hidden className="h-4 w-4" />
        Back to folder
      </Link>
      <div className="flex flex-wrap items-end justify-between gap-4">
        <div>
          <h1 className="page-title">{meta.title}</h1>
          <div className="mt-2 flex flex-wrap items-center gap-2 text-sm text-ink-600">
            <span>
              {`${meta.count} ${unit}${meta.count !== 1 ? "s" : ""}`}
            </span>
            {meta.isPublic ? (
              <span className="font-semibold text-accent-700">
                Public
              </span>
            ) : (
              <span>Private</span>
            )}
            {meta.isOwner && (
              <>
                <span className="rounded-full ring-1 ring-inset ring-ink-300 px-3 py-1 text-xs font-semibold text-ink-700">
                  New {meta.newC}
                </span>
                <span className="rounded-full bg-accent-100 px-3 py-1 text-xs font-semibold text-accent-900">
                  Learn {meta.learn}
                </span>
                <span className="rounded-full bg-accent-700 px-3 py-1 text-xs font-semibold text-paper">
                  Due {meta.due}
                </span>
              </>
            )}
          </div>
        </div>

        <div className="flex flex-wrap items-center gap-2">
          {onEdit && meta.isOwner && (
            <button type="button" onClick={onEdit} className="btn-outline">
              <Pencil aria-hidden className="h-4 w-4" />
              Edit
            </button>
          )}
          {onDelete && meta.isOwner && (
            <button
              type="button"
              onClick={onDelete}
              className="btn-outline"
            >
              <Trash2 aria-hidden className="h-4 w-4" />
              Delete set
            </button>
          )}
          {onStart && meta.isOwner && (
            <button type="button" onClick={onStart} className="btn-primary">
              <Play aria-hidden className="h-4 w-4" />
              {startLabel}
            </button>
          )}
          {!meta.isOwner && (
            <button type="button" onClick={onCopy} className="btn-primary">
              <Copy aria-hidden className="h-4 w-4" />
              Save to My Dashboard
            </button>
          )}
        </div>
      </div>
    </header>
  );
}
