import { ArrowLeft, Trash2 } from "lucide-react";
import { useState } from "react";
import { Link, useLocation, useNavigate } from "react-router-dom";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { useTranslation } from "react-i18next";
import { EmptyState } from "../components/PageState";

type Question = {
  id: string;
  question: string;
  options: { id: string; option: string; correct?: boolean; explanation?: string }[];
  explanation?: string;
};

type DeckMeta = { id: string; title: string; isPublic?: boolean; type: string};

export default function EditMCQs() {
  const location = useLocation();
  const state = location.state as { meta: DeckMeta; questions: Question[] };

  const [title, setTitle] = useState(state?.meta.title || "");
  const [questions, setQuestions] = useState<Question[]>(state?.questions || []);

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
          className="inline-flex items-center gap-1.5 rounded-full text-sm font-semibold text-accent-800 hover:underline focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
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
          <label htmlFor="deck-title" className="mb-2 block text-sm font-semibold text-ink-700">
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

      <QuestionsPreview
        questions={questions}
        onDelete={(idx) => {
          setQuestions((qs) => {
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

function QuestionsPreview({
  questions,
  onDelete,
}: {
  questions: Question[];
  onDelete?: (index: number) => void;
}) {
  const { t } = useTranslation();
  return (
    <div className="space-y-4">
      {questions.map((q, idx) => (
        <div key={q.id} className="surface-card relative rounded-2xl p-5 sm:p-6">
          {onDelete && (
            <button
              type="button"
              onClick={() => onDelete(idx)}
              aria-label={`Delete question ${idx + 1}`}
              className="absolute right-4 top-4 inline-flex cursor-pointer items-center justify-center rounded-full border border-ink-300 bg-paper p-2 text-ink-950 transition-colors hover:bg-ink-100 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ink-950"
            >
              <Trash2 aria-hidden className="h-4 w-4" />
            </button>
          )}
          <div className="mb-3 pr-12 font-semibold text-ink-900">
            Q{idx + 1}. {q.question}
          </div>
          <div className="grid gap-2 sm:grid-cols-2">
            {q.options.map((o) => (
              <div
                key={o.id}
                className={`rounded-xl border px-3 py-2 text-sm text-ink-800 ${
                  o.correct ? "border-accent-300 bg-accent-50" : "border-ink-200 bg-ink-50"
                }`}
              >
                <span className="mr-2 font-semibold">{o.id}.</span>
                {o.option}
              </div>
            ))}
          </div>

          {(q.explanation || q.options.some((o) => o.explanation)) && (
            <details className="mt-3">
              <summary className="cursor-pointer rounded-full text-sm font-semibold text-ink-600 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600">{(t("set.explanation"))}</summary>
              <div className="mt-2 space-y-2 text-sm">
                {q.explanation && (
                  <div className="rounded-xl border border-accent-200 bg-accent-50 p-3 text-accent-800">
                    {q.explanation}
                  </div>
                )}
                {q.options.map(
                  (o) =>
                    o.explanation && (
                      <div
                        key={o.id}
                        className={`rounded-xl border p-3 ${
                          o.correct
                            ? "border-accent-200 bg-accent-50 text-accent-800"
                            : "border-ink-200 bg-ink-50 text-ink-700"
                        }`}
                      >
                        <span className="mr-2 font-semibold">{o.id}.</span>
                        {o.explanation}
                      </div>
                    )
                )}
              </div>
            </details>
          )}
        </div>
      ))}
    </div>
  );
}
