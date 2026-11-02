import { useCallback, useEffect, useRef } from "react";
import { useBeforeUnload, useBlocker } from "react-router-dom";
import { useTranslation } from "react-i18next";

export default function StudyExitGuard({ active }: { active: boolean }) {
  const { t } = useTranslation();
  const blocker = useBlocker(active);
  const dialogRef = useRef<HTMLDialogElement>(null);
  const stayButtonRef = useRef<HTMLButtonElement>(null);

  useBeforeUnload(
    useCallback((event) => {
      if (active) {
        event.preventDefault();
        event.returnValue = "";
      }
    }, [active])
  );

  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (blocker.state === "blocked") {
      if (!dialog.open) dialog.showModal();
      stayButtonRef.current?.focus();
    } else if (dialog.open) {
      dialog.close();
    }
  }, [blocker.state]);

  function stay() {
    if (blocker.state === "blocked") blocker.reset();
  }

  function leave() {
    if (blocker.state === "blocked") blocker.proceed();
  }

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="study-exit-title"
      aria-describedby="study-exit-description"
      onCancel={(event) => {
        event.preventDefault();
        stay();
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget) stay();
      }}
      className="modal-layer fixed inset-0 m-0 h-full w-full max-h-none max-w-none place-items-center border-0 bg-transparent p-4 backdrop:bg-slate-950/50"
    >
      <div className="surface-card w-full max-w-md rounded-2xl bg-white p-6 sm:p-8">
        <h2 id="study-exit-title" className="text-xl font-bold tracking-tight text-slate-950">
          {t("study.exitTitle")}
        </h2>
        <p id="study-exit-description" className="mt-2 text-sm text-slate-600">
          {t("study.exitMessage")}
        </p>
        <div className="mt-6 flex items-center justify-end gap-2">
          <button ref={stayButtonRef} type="button" onClick={stay} className="btn-primary">
            {t("study.stay")}
          </button>
          <button type="button" onClick={leave} className="btn-ghost text-rose-700 hover:text-rose-800">
            {t("study.leave")}
          </button>
        </div>
      </div>
    </dialog>
  );
}
