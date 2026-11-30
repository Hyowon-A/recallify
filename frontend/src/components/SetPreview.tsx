import { Check, Trash2 } from "lucide-react";

// Shared by the set page and the editors, so a question or card looks the same in both.
// Passing onDelete adds a delete button to each item (editors only).

type PreviewQuestion = {
  id: string;
  question: string;
  options: { id: string; option: string; correct?: boolean; explanation?: string }[];
  explanation?: string;
};

type PreviewCard = { id: string; front: string; back: string };

function DeleteButton({ label, onClick }: { label: string; onClick: () => void }) {
  return (
    <button
      type="button"
      onClick={onClick}
      aria-label={label}
      className="absolute right-4 top-4 inline-flex cursor-pointer items-center justify-center rounded-full border border-ink-300 bg-paper p-2 text-ink-950 transition-colors hover:bg-ink-100 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-ink-950"
    >
      <Trash2 aria-hidden className="h-4 w-4" />
    </button>
  );
}

export function QuestionsPreview({
  questions,
  onDelete,
}: {
  questions: PreviewQuestion[];
  onDelete?: (index: number) => void;
}) {
  return (
    <div className="space-y-4">
      {questions.map((q, idx) => (
        <section key={q.id} className="surface-card relative rounded-2xl p-6">
          {onDelete && <DeleteButton label={`Delete question ${idx + 1}`} onClick={() => onDelete(idx)} />}
          <h2 className={`mb-4 font-bold text-ink-900 ${onDelete ? "pr-12" : ""}`}>
            Q{idx + 1}. {q.question}
          </h2>
          <div className="grid gap-2 sm:grid-cols-2">
            {q.options.map((o) => (
              <div
                key={o.id}
                className={`flex items-start gap-2 rounded-xl border px-4 py-3 text-sm ${
                  o.correct
                    ? "border-accent-300 bg-accent-50 text-accent-900"
                    : "border-ink-200 bg-paper text-ink-700"
                }`}
              >
                <span className="font-bold">{o.id}.</span>
                <span className="flex-1">{o.option}</span>
                {o.correct && (
                  <>
                    <Check aria-hidden className="mt-0.5 h-4 w-4 shrink-0 text-accent-700" />
                    <span className="sr-only">Correct answer</span>
                  </>
                )}
              </div>
            ))}
          </div>

          {(q.explanation || q.options.some((o) => o.explanation)) && (
            <details className="mt-4 rounded-xl border border-ink-200 bg-paper px-4 py-3">
              <summary className="cursor-pointer rounded-full text-sm font-semibold text-ink-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600">
                Explanations
              </summary>
              <div className="mt-3 space-y-2 text-sm">
                {q.explanation && (
                  <div className="rounded-xl border border-accent-200 bg-accent-50 p-3 text-accent-900">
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
                            ? "border-accent-200 bg-accent-50 text-accent-900"
                            : "border-ink-200 bg-ink-50 text-ink-700"
                        }`}
                      >
                        <span className="mr-2 font-bold">{o.id}.</span>
                        {o.explanation}
                      </div>
                    ),
                )}
              </div>
            </details>
          )}
        </section>
      ))}
    </div>
  );
}

export function FlashcardsPreview({
  cards,
  onDelete,
}: {
  cards: PreviewCard[];
  onDelete?: (index: number) => void;
}) {
  return (
    <div className="space-y-4">
      {cards.map((c, idx) => (
        <section key={c.id} className="surface-card relative rounded-2xl p-6">
          {onDelete && <DeleteButton label={`Delete card ${idx + 1}`} onClick={() => onDelete(idx)} />}
          <h2 className={`mb-3 font-bold text-ink-900 ${onDelete ? "pr-12" : ""}`}>Card {idx + 1}</h2>
          <div className="grid gap-3 sm:grid-cols-2">
            {(["Front", "Back"] as const).map((side) => (
              <div key={side} className="rounded-xl border border-ink-200 bg-paper p-4">
                <div className="mb-1 text-xs font-semibold text-ink-500">{side}</div>
                <div className="whitespace-pre-wrap text-sm text-ink-800">
                  {side === "Front" ? c.front : c.back}
                </div>
              </div>
            ))}
          </div>
        </section>
      ))}
    </div>
  );
}
