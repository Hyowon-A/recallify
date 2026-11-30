import { Link } from "react-router-dom";
import { ArrowLeft } from "lucide-react";

// Header for both study modes: back link, set title, progress.
export default function StudyHeader({
  title,
  setId,
  unit,
  total,
  index,
  progressPct,
}: {
  title: string;
  setId: string;
  unit: "card" | "question";
  total: number;
  index: number;
  progressPct: number;
}) {
  return (
    <header className="mb-6 space-y-3">
      <Link to={`/sets/${setId}`} className="back-link">
        <ArrowLeft aria-hidden className="h-4 w-4" />
        Back to set
      </Link>
      <div>
        <h1 className="page-title">{title}</h1>
        {total > 0 && (
          <p className="mt-1 text-sm text-ink-600">
            {total} {unit}
            {total === 1 ? "" : "s"}
          </p>
        )}
      </div>
      {total > 0 && (
        <div className="flex items-center gap-3">
          <div
            role="progressbar"
            aria-label="Progress"
            aria-valuemin={0}
            aria-valuemax={total}
            aria-valuenow={index}
            className="h-2 w-full rounded-full bg-ink-200"
          >
            <div className="h-full rounded-full bg-accent-500" style={{ width: `${progressPct}%` }} />
          </div>
          <span className="shrink-0 text-sm font-semibold tabular-nums text-ink-600">
            {index} / {total}
          </span>
        </div>
      )}
    </header>
  );
}
