import { useCallback, useEffect, useRef, useState } from "react";
import { FileText, Sparkles, Upload, X } from "lucide-react";
import { fetchWithAuth } from "../auth";
import { API_BASE_URL } from "../config";
import { responseError } from "../error";

const MAX_COUNT = 20;
const MAX_PDF_BYTES = 5 * 1024 * 1024;
const duplicateSetTitleMessage = "You already have a set with this title.";
const focusRing =
  "focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600";

type SetType = "MCQ" | "FLASHCARD";

// The backend doesn't report progress, so stages advance on a timer tuned to measured
// timings (topic planning ~1s, two parallel batches ~10s). `at` is seconds since Generate.
const STAGES = [
  { at: 0, label: "Reading your PDF...", progress: 0.15 },
  { at: 2, label: "Picking the key topics...", progress: 0.3 },
  { at: 4, label: "Writing your questions...", progress: 0.65 },
  { at: 14, label: "Almost done, checking for duplicates...", progress: 0.9 },
] as const;
type Level = "easy" | "normal" | "hard";
const LEVEL_LABEL: Record<Level, string> = { easy: "Easy", normal: "Normal", hard: "Hard" };
const GENERATION_ERROR = {
  busy: "The server is busy. Please try again shortly.",
  alreadyRunning: "You already have a set being generated. Wait for it to finish, then try again.",
  tooManyAttempts: "Too many attempts. Please wait a minute and try again.",
  tooLarge: "Choose a PDF up to 5 MB.",
  failed: "Couldn't generate your set. Please try again.",
  duplicateTitle: "You already have a set with this title.",
  monthlyLimit: "You've used all your generations for this month.",
};

export default function CreateModal({
  type,
  folder,
  onClose,
  onCreated,
}: {
  type: SetType;
  folder?: { id: string | number };
  onClose: () => void;
  onCreated: () => void;
}) {
  const dialogRef = useRef<HTMLDialogElement>(null);

  const [deckTitle, setDeckTitle] = useState("");
  const [deckType, setDeckType] = useState<SetType>(type);
  const [file, setFile] = useState<File | null>(null);
  const [dragging, setDragging] = useState(false);
  const [count, setCount] = useState(10);
  // Text shown in the box; clamped into `count` on blur so typing "21" works.
  const [countText, setCountText] = useState("10");
  const [level, setLevel] = useState<Level>("normal");

  const [loading, setLoading] = useState(false);
  const [stage, setStage] = useState(0);
  const [fieldError, setFieldError] = useState<"title" | "file" | "fileType" | "tooLarge" | null>(null);
  const fileError =
    fieldError === "tooLarge" ? GENERATION_ERROR.tooLarge :
    fieldError === "file" ? "Please upload a file." : fieldError === "fileType" ? "Only PDF files can be used." : null;
  const [generationError, setGenerationError] = useState<
    keyof typeof GENERATION_ERROR | null
  >(null);
  const [requestsRemaining, setRequestsRemaining] = useState<number | null>(null);
  const [quotaChecked, setQuotaChecked] = useState(false);

  const unit = deckType === "MCQ" ? "question" : "card";

  const refreshRequestsRemaining = useCallback(async () => {
    try {
      const res = await fetchWithAuth(`${API_BASE_URL}/generation/requestsRemaining`);
      if (res.ok) {
        const quota = await res.json();
        setRequestsRemaining(quota.remaining);
      }
    } catch {
      // Quota display is informational; the generation request remains authoritative.
    } finally {
      setQuotaChecked(true);
    }
  }, []);

  useEffect(() => {
    void refreshRequestsRemaining();
  }, [refreshRequestsRemaining]);

  function closeDialog() {
    if (dialogRef.current?.open) dialogRef.current.close();
  }

  function closeModal() {
    closeDialog();
    onClose();
  }

  function pickFile(f: File | undefined) {
    if (!f) return;
    // `accept` only filters the picker; drag and drop and "All files" bypass it.
    const isPdf = f.type === "application/pdf" || f.name.toLowerCase().endsWith(".pdf");
    if (!isPdf) {
      setFieldError("fileType");
      return;
    }
    if (f.size > MAX_PDF_BYTES) {
      setFieldError("tooLarge");
      return;
    }
    setFile(f);
    setFieldError(null);
  }

  async function handleGenerate() {
    if (!deckTitle.trim()) {
      setFieldError("title");
      return;
    }
    if (!file) {
      setFieldError("file");
      return;
    }

    setLoading(true);
    setFieldError(null);
    setGenerationError(null);

    let setId: string | number | undefined;
    let generationSucceeded = false;
    let failure: keyof typeof GENERATION_ERROR | undefined;
    try {
      const createRes = await fetchWithAuth(`${API_BASE_URL}/set/create`, {
        method: "POST",
        body: JSON.stringify({
          title: deckTitle,
          isPublic: false,
          count: count,
          ...(folder?.id ? { folderId: Number(folder.id) } : {}),
        }),
      });

      if (!createRes.ok) {
        const message = await responseError(createRes);
        throw new Error(`Create set failed: ${message}`);
      }

      ({ id: setId } = await createRes.json());
      const form = new FormData();
      form.append("setId", String(setId));
      form.append("count", String(count));
      form.append("level", String(level));
      form.append("file", file);

      const genUrl =
        deckType === "MCQ"
          ? `${API_BASE_URL}/mcq/generate-from-pdf`
          : `${API_BASE_URL}/flashcard/generate-from-pdf`;

      const genRes = await fetchWithAuth(genUrl, {
        method: "POST",
        body: form,
      });

      if (!genRes.ok) {
        if (genRes.status === 409) failure = "alreadyRunning";
        if (genRes.status === 413) failure = "tooLarge";
        // The monthly quota is also a 429, but has no Retry-After.
        if (genRes.status === 429 && genRes.headers.has("Retry-After")) failure = "tooManyAttempts";
        if (genRes.status === 503 && genRes.headers.has("Retry-After")) failure = "busy";
        throw new Error(
          (await responseError(genRes)) || `Generation failed (${genRes.status})`,
        );
      }
      generationSucceeded = true;
      closeDialog();
      onCreated();
    } catch (error) {
      console.error("Set generation failed", error);
      if (setId !== undefined && !generationSucceeded) {
        try {
          const deleteRes = await fetchWithAuth(
            `${API_BASE_URL}/set/delete/${setId}`,
            { method: "DELETE" },
          );
          if (!deleteRes.ok) {
            console.error("Failed to delete incomplete set", {
              setId,
              status: deleteRes.status,
              response: await responseError(deleteRes),
            });
          }
        } catch (cleanupError) {
          console.error("Failed to delete incomplete set", cleanupError);
        }
      }
      const message = error instanceof Error ? error.message : "";
      setGenerationError(failure ?? (message.includes("Monthly generation limit")
        ? "monthlyLimit"
        : message.includes(duplicateSetTitleMessage) ? "duplicateTitle" : "failed"));
      await refreshRequestsRemaining();
    } finally {
      setLoading(false);
    }
  }

  useEffect(() => {
    if (!loading) return;
    setStage(0);
    const timers = STAGES.slice(1).map((s, i) =>
      setTimeout(() => setStage(i + 1), s.at * 1000),
    );
    return () => timers.forEach(clearTimeout);
  }, [loading]);

  // Native dialog keeps keyboard focus inside while it is open.
  useEffect(() => {
    const dialog = dialogRef.current;
    if (!dialog) return;
    if (!dialog.open) dialog.showModal();
    const prevOverflow = document.body.style.overflow;
    document.body.style.overflow = "hidden";
    return () => {
      if (dialog.open) dialog.close();
      document.body.style.overflow = prevOverflow;
    };
  }, []);

  const segment = (active: boolean) =>
    `flex-1 rounded-full px-4 py-2.5 text-sm font-semibold transition-colors ${focusRing} ${
      active ? "bg-ink-900 text-paper" : "text-ink-600 hover:bg-ink-100"
    }`;
  const segmented =
    "flex rounded-full bg-paper p-1 ring-1 ring-ink-200";
  const labelCls = "mb-1.5 block text-sm font-semibold text-ink-800";

  return (
    <dialog
      ref={dialogRef}
      aria-labelledby="create-title"
      onCancel={(event) => {
        // Cancelling the file picker fires a bubbling `cancel` on the input; only Escape on the dialog closes it.
        if (event.target !== event.currentTarget) return;
        event.preventDefault();
        if (!loading) closeModal();
      }}
      onClick={(event) => {
        if (event.target === event.currentTarget && !loading) closeModal();
      }}
      className="modal-layer fixed inset-0 m-0 grid h-full w-full max-h-none max-w-none place-items-center border-0 bg-transparent p-4 backdrop:bg-ink-950/50"
    >
      <div
        className="surface-card relative flex max-h-[calc(100dvh-2rem)] w-full max-w-lg flex-col overflow-hidden rounded-2xl bg-paper"
      >
        <header className="flex shrink-0 items-start gap-4 px-5 pb-3 pt-5 sm:px-6">
          <span className="icon-tile">
            <Sparkles aria-hidden className="h-5 w-5" />
          </span>
          <div className="min-w-0 flex-1">
            <h2
              id="create-title"
              className="text-xl font-bold tracking-[-0.02em] text-ink-950"
            >
              {deckType === "MCQ"
                ? "Create MCQs"
                : "Create flashcards"}
            </h2>
            <p className="mt-1 text-sm text-ink-600">Upload notes → AI generates questions.</p>
          </div>
          <button
            type="button"
            aria-label="Close"
            disabled={loading}
            onClick={closeModal}
            className="btn-close"
          >
            <X aria-hidden className="h-5 w-5" />
          </button>
        </header>

        <div className="min-h-0 flex-1 overflow-y-auto [scrollbar-width:none] [&::-webkit-scrollbar]:hidden">
          <fieldset
            disabled={loading}
            aria-busy={loading}
            className="min-w-0 space-y-4 px-5 pb-4 sm:px-6 [&_:disabled]:cursor-not-allowed [&_:disabled]:opacity-60"
          >
            <div className="grid gap-4 sm:grid-cols-[minmax(0,1fr)_8rem]">
              <div>
                <label htmlFor="deck-title" className={labelCls}>
                  Set title
                </label>
                <div
                  className={`field-shell rounded-xl px-4 py-2.5 ${
                    fieldError === "title" ? "!border-ink-400" : ""
                  }`}
                >
                  <input
                    id="deck-title"
                    autoFocus
                    value={deckTitle}
                    onChange={(e) => {
                      setDeckTitle(e.target.value);
                      if (fieldError === "title") setFieldError(null);
                    }}
                    aria-invalid={fieldError === "title" ? true : undefined}
                    aria-describedby={fieldError === "title" ? "deck-title-error" : undefined}
                    className="w-full bg-transparent outline-none"
                  />
                </div>
                {fieldError === "title" && (
                  <p id="deck-title-error" role="alert" className="mt-1.5 text-sm font-medium text-ink-950">
                    Please enter a set title.
                  </p>
                )}
              </div>

              <div>
                <label htmlFor="deck-count" className={labelCls}>
                  Questions
                </label>
                <div className="field-shell flex items-center rounded-xl px-4 py-2.5">
                  <input
                    id="deck-count"
                    type="number"
                    inputMode="numeric"
                    min={1}
                    max={MAX_COUNT}
                    value={countText}
                    onChange={(e) => {
                      const text = e.target.value.replace(/\D/g, "").slice(0, 2);
                      setCountText(text);
                      if (text) setCount(Math.max(1, Math.min(MAX_COUNT, Number(text))));
                    }}
                    onBlur={() => setCountText(String(count))}
                    className="w-full min-w-0 bg-transparent text-right font-semibold outline-none"
                  />
                  <span className="ml-2 shrink-0 text-sm text-ink-500">/ {MAX_COUNT}</span>
                </div>
              </div>
            </div>

            <div className="grid gap-4 sm:grid-cols-2">
              <div>
                <span id="type-label" className={labelCls}>
                  Type
                </span>
                <div role="group" aria-labelledby="type-label" className={segmented}>
                  {(["MCQ", "FLASHCARD"] as const).map((value) => (
                    <button
                      key={value}
                      type="button"
                      aria-pressed={deckType === value}
                      className={`${segment(deckType === value)} !px-2`}
                      onClick={() => setDeckType(value)}
                    >
                      {value === "MCQ" ? "MCQ" : "Flashcard"}
                    </button>
                  ))}
                </div>
              </div>
              <div>
                <span id="level-label" className={labelCls}>
                  Difficulty
                </span>
                <div role="group" aria-labelledby="level-label" className={segmented}>
                  {(["easy", "normal", "hard"] as const).map((value) => (
                    <button
                      key={value}
                      type="button"
                      aria-pressed={level === value}
                      className={`${segment(level === value)} !px-2`}
                      onClick={() => setLevel(value)}
                    >
                      {LEVEL_LABEL[value]}
                    </button>
                  ))}
                </div>
              </div>
            </div>

            <div>
              <span id="file-label" className={labelCls}>
                PDF
              </span>
              {file ? (
                <div className="flex items-center gap-3 rounded-xl bg-accent-50 px-4 py-2">
                  <FileText aria-hidden className="h-5 w-5 shrink-0 text-accent-800" />
                  <span className="min-w-0 flex-1 truncate text-sm font-medium text-accent-900" title={file.name}>
                    {file.name}
                  </span>
                  <button
                    type="button"
                    aria-label={`Remove ${file.name}`}
                    onClick={() => setFile(null)}
                    className={`grid h-8 w-8 shrink-0 cursor-pointer place-items-center rounded-full text-accent-900 transition-colors hover:bg-accent-100 ${focusRing}`}
                  >
                    <X aria-hidden className="h-4 w-4" />
                  </button>
                </div>
              ) : (
                <div
                  onDragOver={(e) => {
                    e.preventDefault();
                    setDragging(true);
                  }}
                  onDragLeave={() => setDragging(false)}
                  onDrop={(e) => {
                    e.preventDefault();
                    setDragging(false);
                    pickFile(e.dataTransfer.files?.[0]);
                  }}
                  className={`flex flex-wrap items-center justify-between gap-3 rounded-xl border-2 border-dashed px-4 py-3 transition-colors ${
                    dragging
                      ? "border-accent-500 bg-accent-50"
                      : fileError
                        ? "border-ink-400 bg-paper"
                        : "border-ink-300 bg-paper"
                  }`}
                >
                  <p className="text-sm font-semibold text-ink-900">Drag & drop a PDF (max 5 MB)</p>
                  <label
                    htmlFor="deck-file"
                    className="btn-ghost !py-2 bg-paper ring-1 ring-ink-200 focus-within:outline focus-within:outline-2 focus-within:outline-offset-2 focus-within:outline-accent-600"
                  >
                    <Upload aria-hidden className="h-4 w-4" />
                    Choose file
                    <input
                      id="deck-file"
                      type="file"
                      accept=".pdf,application/pdf"
                      className="sr-only"
                      aria-describedby={fileError ? "deck-file-error" : undefined}
                      onChange={(e) => {
                        pickFile(e.target.files?.[0]);
                        e.target.value = ""; // allow picking the same file again after an error
                      }}
                    />
                  </label>
                </div>
              )}
              {fileError && (
                <p id="deck-file-error" role="alert" className="mt-1.5 text-sm font-medium text-ink-950">
                  {fileError}
                </p>
              )}
            </div>

            {generationError && (
              <p
                role="alert"
                className="rounded-xl border border-ink-300 bg-ink-100 px-4 py-2.5 text-sm font-medium text-ink-950"
              >
                {GENERATION_ERROR[generationError]}
              </p>
            )}
            {quotaChecked && requestsRemaining !== null && (
              <p aria-live="polite" className="text-sm text-ink-600">
                {requestsRemaining} generation{requestsRemaining === 1 ? "" : "s"} left this month
              </p>
            )}
          </fieldset>
        </div>

        <footer className="shrink-0 space-y-3 border-t border-ink-200 bg-paper px-5 py-3 sm:px-6">
          {loading && (
            <div role="status" className="space-y-2">
              <p className="text-sm font-medium text-ink-700">
                {STAGES[stage].label}
              </p>
              <div className="h-1.5 overflow-hidden rounded-full bg-accent-100">
                <div
                  className="h-full origin-left rounded-full bg-accent-600 motion-safe:transition-transform motion-safe:duration-[1500ms] motion-safe:ease-out"
                  style={{ transform: `scaleX(${STAGES[stage].progress})` }}
                />
              </div>
            </div>
          )}
          <div className="flex flex-wrap items-center justify-between gap-3">
            <p className="text-sm text-ink-600">
              {count} {unit}
              {count !== 1 ? "s" : ""} · {LEVEL_LABEL[level]}
            </p>
            <div className="flex items-center gap-2">
              <button type="button" onClick={handleGenerate} disabled={loading || requestsRemaining === 0} className="btn-primary">
                <Sparkles aria-hidden className="h-4 w-4" />
                {loading
                  ? "Generating..."
                  : deckType === "MCQ"
                    ? "Generate MCQs"
                    : "Generate flashcards"}
              </button>
            </div>
          </div>
        </footer>
      </div>
    </dialog>
  );
}
