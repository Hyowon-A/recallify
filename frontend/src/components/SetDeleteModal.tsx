import { useEffect, useRef } from "react";
import { Trash2 } from "lucide-react";

type Props = {
  open: boolean;
  itemName?: string;            // e.g. set title
  description?: string;
  loading?: boolean;            // disable buttons while deleting
  onDelete: () => void;
  onClose: () => void;
};

export default function SetDeleteModal({
  open,
  itemName = "this set",
  description,
  loading = false,
  onDelete,
  onClose,
}: Props) {
  const dialogRef = useRef<HTMLDialogElement | null>(null);
  const deleteBtnRef = useRef<HTMLButtonElement | null>(null);

  // Native dialog keeps keyboard focus inside while it is open.
  useEffect(() => {
    if (!open) return;
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!dialog.open) dialog.showModal();
    deleteBtnRef.current?.focus();
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      if (dialog.open) dialog.close();
      document.body.style.overflow = prevOverflow;
    };
  }, [open]);

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="delete-title"
      onCancel={(event) => {
        event.preventDefault();
        onClose();
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose();
      }}
      className={`modal-layer fixed inset-0 m-0 h-full w-full max-h-none max-w-none place-items-center border-0 bg-transparent p-4 backdrop:bg-slate-950/50 ${open ? "grid" : "hidden"}`}
    >
      <div className="surface-card relative w-full max-w-md rounded-2xl bg-white p-6 sm:p-8">
        <div className="grid h-11 w-11 place-items-center rounded-xl bg-red-100 text-red-700">
          <Trash2 aria-hidden className="h-5 w-5" />
        </div>
        <h2 id="delete-title" className="mt-4 text-xl font-bold tracking-tight text-slate-950">
          Delete {itemName}?
        </h2>
        <p className="mt-2 text-sm text-slate-600">
          {description ??
            `This action cannot be undone. All questions and progress in ${itemName} will be permanently removed.`}
        </p>
        <div className="mt-6 flex items-center justify-end gap-2">
          <button
            onClick={onClose}
            disabled={loading}
            className="btn-ghost disabled:cursor-not-allowed disabled:opacity-50"
          >
            Cancel
          </button>
          <button
            ref={deleteBtnRef}
            onClick={onDelete}
            disabled={loading}
            className="ml-2 inline-flex cursor-pointer items-center justify-center rounded-full bg-red-700 px-5 py-2.5 text-sm font-semibold text-white transition-colors hover:bg-red-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-red-600 disabled:cursor-not-allowed disabled:opacity-50"
          >
            {loading ? "Deleting…" : "Delete"}
          </button>
        </div>
      </div>
    </dialog>
  );
}
