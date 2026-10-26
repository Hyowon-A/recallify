import { useEffect, useRef } from "react";
import { useNavigate, useParams } from "react-router-dom";
import { PartyPopper } from "lucide-react";

export default function FinalResultModal({
  correct,
  total,
  open,
  mode = "MCQ", // "MCQ" | "FLASHCARD"
}: {
  correct: number;
  total: number;
  open: boolean;
  mode?: "MCQ" | "FLASHCARD";
}) {
  const navigate = useNavigate();
  const { setId } = useParams<{ setId: string }>();
  const dialogRef = useRef<HTMLDialogElement>(null);

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!open) {
      if (dialog.open) dialog.close();
      return;
    }
    if (!dialog.open) dialog.showModal();
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      if (dialog.open) dialog.close();
      document.body.style.overflow = prevOverflow;
    };
  }, [open]);

  function backToSet() {
    if (dialogRef.current?.open) dialogRef.current.close();
    navigate(`/sets/${setId}`);
  }

  // Calculate score % only if MCQ mode
  const scorePercent = total > 0 ? Math.round((correct / total) * 100) : 0;

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="final-result-title"
      onCancel={(event) => {
        event.preventDefault();
        backToSet();
      }}
      className={`modal-layer fixed inset-0 m-0 h-full w-full max-h-none max-w-none place-items-center border-0 bg-transparent p-4 backdrop:bg-slate-950/50 ${open ? "grid" : "hidden"}`}
    >
      <div
        className="surface-card w-full max-w-sm rounded-2xl bg-white p-6 text-center"
      >
        <span className="icon-tile mx-auto mb-4">
          <PartyPopper aria-hidden className="h-5 w-5" />
        </span>
        <h2 id="final-result-title" className="mb-4 text-2xl font-bold text-slate-950">
          {mode === "MCQ" ? "Quiz Complete!" : "Session Complete!"}
        </h2>

        {mode === "MCQ" ? (
          <>
            <p className="mb-2 text-lg font-bold text-slate-900">
              Your Score: {correct} / {total}
            </p>
            <p className="mb-6 text-slate-600">{scorePercent}% correct</p>
          </>
        ) : (
          <p className="mb-6 text-slate-600">
            You reviewed all <span className="font-bold text-slate-900">{total}</span> cards
          </p>
        )}

        <button
          type="button"
          autoFocus
          onClick={backToSet}
          className="btn-primary"
        >
          Back to the Set
        </button>
      </div>
    </dialog>
  );
}
