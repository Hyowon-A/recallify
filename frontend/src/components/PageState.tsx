import type { ReactNode } from "react";
import { FolderOpen, RefreshCw } from "lucide-react";

export function SkeletonGrid({ count = 6, list = false }: { count?: number; list?: boolean }) {
  return (
    <div className={`grid grid-cols-1 gap-4 ${list ? "" : "sm:grid-cols-2"}`} aria-busy="true">
      {Array.from({ length: count }).map((_, i) => (
        <div key={i} className={`${list ? "h-[4.5rem]" : "h-40"} rounded-2xl bg-slate-200/70 motion-safe:animate-pulse`} />
      ))}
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
    <div className="flex flex-col items-center gap-3 rounded-2xl border border-dashed border-slate-300 bg-white px-6 py-12 text-center">
      <span className="icon-tile">
        <FolderOpen aria-hidden className="h-5 w-5" />
      </span>
      <p className="font-bold text-slate-900">{title}</p>
      {body && <p className="max-w-sm text-sm leading-6 text-slate-600">{body}</p>}
      {children}
    </div>
  );
}

export function ErrorState({ message, onRetry }: { message: string; onRetry?: () => void }) {
  return (
    <div
      role="alert"
      className="flex flex-wrap items-center justify-between gap-3 rounded-xl border border-red-200 bg-red-50 px-4 py-3 text-sm text-red-700"
    >
      <span>{message}</span>
      {onRetry && (
        <button
          type="button"
          onClick={onRetry}
          className="inline-flex cursor-pointer items-center gap-2 rounded-full bg-white px-4 py-2 font-semibold text-red-700 ring-1 ring-red-200 transition-colors hover:bg-red-100 focus-visible:outline focus-visible:outline-2 focus-visible:outline-red-700"
        >
          <RefreshCw aria-hidden className="h-4 w-4" />
          Retry
        </button>
      )}
    </div>
  );
}
