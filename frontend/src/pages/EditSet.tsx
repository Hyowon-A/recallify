import { useState } from "react";
import { Link, useLocation, useNavigate, useParams } from "react-router-dom";
import { useQueryClient } from "@tanstack/react-query";
import { ArrowLeft } from "lucide-react";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { errorMessage, responseError } from "../error";
import { EmptyState } from "../components/PageState";
import { FlashcardsPreview, QuestionsPreview } from "../components/SetPreview";

type Question = {
  id: string;
  question: string;
  options: { id: string; option: string; correct?: boolean; explanation?: string }[];
  explanation?: string;
};
type Flashcard = { id: string; front: string; back: string };
type EditState = {
  meta: { id: string; title: string; type: "MCQ" | "FLASHCARD" };
  questions?: Question[];
  cards?: Flashcard[];
};

export default function EditSet() {
  const { setId } = useParams<{ setId: string }>();
  const state = useLocation().state as EditState | null;
  const nav = useNavigate();
  const queryClient = useQueryClient();

  const [title, setTitle] = useState(state?.meta.title ?? "");
  const [questions, setQuestions] = useState<Question[]>(state?.questions ?? []);
  const [cards, setCards] = useState<Flashcard[]>(state?.cards ?? []);
  const [deletedIds, setDeletedIds] = useState<string[]>([]);
  const [saving, setSaving] = useState(false);
  const [saveError, setSaveError] = useState<string | null>(null);

  // The editor gets its data from the set page; a reload loses it.
  if (!state) {
    return (
      <div className="space-y-6 pb-8">
        <BackLink to={`/sets/${setId}`} />
        <EmptyState title="Nothing to edit" body="Open the editor from the set page. Reloading it clears unsaved changes." />
      </div>
    );
  }
  const { meta } = state;

  async function handleSave() {
    setSaving(true);
    setSaveError(null);
    try {
      const body: { setId: string; type: string; title?: string; deletedIds?: string[] } = {
        setId: meta.id,
        type: meta.type,
      };
      if (title.trim() && title !== meta.title) body.title = title;
      if (deletedIds.length > 0) body.deletedIds = deletedIds;

      const res = await fetchWithAuth(`${API_BASE_URL}/set/edit`, {
        method: "POST",
        body: JSON.stringify(body),
      });
      if (!res.ok) throw new Error(await responseError(res));
      // Refresh the set before leaving, so it never shows the deleted items.
      await queryClient.invalidateQueries({ queryKey: ["set", meta.id], refetchType: "all" });
      queryClient.invalidateQueries({ queryKey: ["folderSets"] });
      nav(`/sets/${meta.id}`);
    } catch (e: unknown) {
      setSaveError(errorMessage(e, "Couldn't save your changes. Please try again."));
    } finally {
      setSaving(false);
    }
  }

  function remove<T extends { id: string }>(items: T[], setItems: (items: T[]) => void, idx: number) {
    setDeletedIds((ids) => [...ids, items[idx].id]);
    setItems(items.filter((_, i) => i !== idx));
  }

  return (
    <div className="space-y-6 pb-8">
      <header className="space-y-3">
        <BackLink to={`/sets/${meta.id}`} />
        <h1 className="page-title">Edit set</h1>
      </header>

      <section className="surface-card space-y-5 rounded-2xl p-6">
        <div>
          <label htmlFor="set-title" className="mb-1.5 block text-sm font-semibold text-ink-800">
            Set title
          </label>
          <input
            id="set-title"
            className="field-shell w-full rounded-xl bg-transparent px-4 py-3 outline-none"
            value={title}
            onChange={(e) => setTitle(e.target.value)}
          />
        </div>

        {saveError && (
          <p role="alert" className="rounded-xl border border-ink-300 bg-ink-100 px-3 py-2 text-sm text-ink-950">
            {saveError}
          </p>
        )}

        <div className="flex justify-end">
          <button type="button" disabled={saving} onClick={handleSave} className="btn-primary">
            {saving ? "Saving..." : "Save changes"}
          </button>
        </div>
      </section>

      {meta.type === "MCQ" ? (
        <QuestionsPreview questions={questions} onDelete={(idx) => remove(questions, setQuestions, idx)} />
      ) : (
        <FlashcardsPreview cards={cards} onDelete={(idx) => remove(cards, setCards, idx)} />
      )}
    </div>
  );
}

function BackLink({ to }: { to: string }) {
  return (
    <Link to={to} className="back-link">
      <ArrowLeft aria-hidden className="h-4 w-4" />
      Back to set
    </Link>
  );
}
