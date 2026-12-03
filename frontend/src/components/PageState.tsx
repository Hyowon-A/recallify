import type { ReactNode } from "react";
import { FolderOpen, RefreshCw } from "lucide-react";

export function SkeletonGrid({ count = 6, list = false }: { count?: number; list?: boolean }) {
  return (
    <div className={`grid grid-cols-1 gap-4 ${list ? "" : "sm:grid-cols-2"}`} aria-busy="true">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className={`${list ? "h-[4.5rem]" : "h-40"} rounded-2xl bg-ink-200/70 motion-safe:animate-pulse`} />
      ))}
    </div>
  );
}

// Whole-page loading state: placeholder bars stand in for the title, so nothing
// real (titles, counts, buttons) shows until the data arrives.
export function PageSkeleton({ children }: { children?: ReactNode }) {
  const bar = "rounded-xl bg-ink-200/70 motion-safe:animate-pulse";
  return (
    <div aria-busy="true" aria-label="Loading" className="space-y-6 pb-8">
      <div className="space-y-3">
        <div className={`h-9 w-2/3 max-w-sm ${bar}`} />
        <div className={`h-4 w-40 ${bar}`} />
      </div>
      {children ?? <SkeletonGrid />}
    </div>
  );
}

export function EmptyState({
  title,
  body,
  children,
}: {
  title: string;
  body?: string;
  children?: ReactNode;
}) {
  return (
    <div className="flex flex-col items-center gap-3 rounded-2xl border border-dashed border-ink-300 bg-paper px-6 py-12 text-center">
      <span className="icon-tile">
        <FolderOpen aria-hidden className="h-5 w-5" />
      </span>
      <p className="font-bold text-ink-900">{title}</p>
      {body && <p className="max-w-sm text-sm leading-6 text-ink-600">{body}</p>}
      {children}
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div
      role="alert"
      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-ink-300 bg-ink-100 px-4 py-3 text-sm text-ink-950"
    >
      <span>{message}</span>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="btn-outline"
        >
          <RefreshCw aria-hidden className="h-4 w-4" />
          Retry
        </button>
      )}
    </div>
  );
}
