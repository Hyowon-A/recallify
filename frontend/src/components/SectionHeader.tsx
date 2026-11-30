import { Plus } from "lucide-react";

export default function SectionHeader({
  title,
  onAdd,
  disabled,
}: {
  title: string;
  onAdd?: () => void;
  disabled?: boolean;
}) {
  return (
    <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
      <h2 className="text-2xl font-bold tracking-[-0.02em] text-ink-950">{title}</h2>
      {onAdd && (
        <button type="button" onClick={onAdd} disabled={disabled} className="btn-outline">
          <Plus aria-hidden className="h-4 w-4" />
          New set
        </button>
      )}
    </div>
  );
}
