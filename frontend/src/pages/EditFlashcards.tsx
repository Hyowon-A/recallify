import { ArrowLeft, Trash2 } from "lucide-react";
import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../components/PageState";

type Flashcard = {
  id: string;
  front: string;
  back: string;
};

type DeckMeta = { id: string; title: string; isPublic?: boolean, type: string};

export default function EditFlashcards() {
  const location = useLocation();
  const state = location.state as { meta: DeckMeta; cards: Flashcard[] };

  const [title, setTitle] = useState(state?.meta.title || "");
  const [cards, setCards] = useState<Flashcard[]>(state?.cards || []);

  const [saving, setSaving] = useState(false);
  const [deletedIds, setDeletedIds] = useState<Set<string>>(new Set());

  const nav = useNavigate();

  const { t } = useTranslation();

  async function handleSave() {
    setSaving(true);

    try {
      const body: {
        setId: string;
        type: string;
        title?: string;
        deletedIds?: string[];
      } = {
        setId: state.meta.id,
        type: state.meta.type,
      }

      if (title !== state.meta.title && title.trim() !== "") {
        body.title = title;
      }
      if (deletedIds.size > 0) {
        body.deletedIds = Array.from(deletedIds);
      }

      await fetchWithAuth(`${API_BASE_URL}/set/edit`, {
        method: "POST",
        body: JSON.stringify(body),
      });
      nav(`/sets/${state.meta.id}`);
    } catch {
      // stay in edit mode; saving resets below
    } finally {
      setSaving(false);
    }
  }

  if (!state) return <EmptyState title="No data passed to editor." />;

  return (
    <div className="mx-auto max-w-3xl space-y-6 pb-8">
      <header className="space-y-3">
        <Link
          to={`/sets/${state.meta.id}`}
          className="inline-flex items-center gap-1.5 rounded-full text-sm font-semibold text-emerald-800 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600"
        >
          <ArrowLeft aria-hidden className="h-4 w-4" />
          {t("set.backButton")}
        </Link>
        <h1 className="page-title">
          {t("set.edit")}: {title}
        </h1>
      </header>

      <section className="surface-card space-y-5 rounded-2xl p-5 sm:p-6">
        <div>
          <label htmlFor="deck-title" className="mb-2 block text-sm font-semibold text-slate-700">
            {t("create.title")}
          </label>
          <input
            id="deck-title"
            className="field-shell w-full rounded-xl bg-transparent px-4 py-3 outline-none"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
          />
        </div>

        <div className="flex justify-end">
          <button type="button" disabled={saving} onClick={handleSave} className="btn-primary">
            {saving ? t("set.save.ing") : t("set.save.change")}
          </button>
        </div>
      </section>

      <FlashcardsPreview
        cards={cards}
        onDelete={(idx) => {
          setCards((qs) => {
            const qToDelete = qs[idx];
            if (qToDelete) {
              setDeletedIds((prev) => new Set(prev).add(qToDelete.id));
            }
            return qs.filter((_, i) => i !== idx);
          });
      }} />
    </div>
  );
}

function FlashcardsPreview({
  cards,
  onDelete,
}: {
  cards: Flashcard[];
  onDelete?: (index: number) => void;
}) {
  const { t } = useTranslation();
  return (
    <div className="space-y-4">
      {cards.map((c, idx) => (
        <div key={c.id} className="surface-card relative rounded-2xl p-5 sm:p-6">
          {onDelete && (
            <button
              type="button"
              onClick={() => onDelete(idx)}
              aria-label={`Delete card ${idx + 1}`}
              className="absolute right-4 top-4 inline-flex cursor-pointer items-center justify-center rounded-full border border-red-200 bg-white p-2 text-red-700 transition-colors hover:bg-red-50 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-600"
            >
              <Trash2 aria-hidden className="h-4 w-4" />
            </button>
          )}
          <div className="mb-3 pr-12 text-sm font-semibold text-slate-600">{(t("set.card"))} {idx + 1}</div>
          <div className="grid gap-3 sm:grid-cols-2">
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="mb-1 text-xs font-bold uppercase tracking-[0.18em] text-slate-600">{(t("set.front"))}</div>
              <div className="whitespace-pre-wrap text-sm text-slate-800">{c.front}</div>
            </div>
            <div className="rounded-xl border border-slate-200 bg-slate-50 p-3">
              <div className="mb-1 text-xs font-bold uppercase tracking-[0.18em] text-slate-600">{(t("set.back"))}</div>
              <div className="whitespace-pre-wrap text-sm text-slate-800">{c.back}</div>
            </div>
          </div>
        </div>
      ))}
    </div>
  );
}
