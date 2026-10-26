import { useTranslation } from "react-i18next";

export default function SectionHeader({
  title,
  onAdd,
  disabled,
  eyebrow = "Decks",
}: {
  title: string;
  onAdd?: () => void;
  disabled?: boolean;
  eyebrow?: string;
}) {
  const { t } = useTranslation();

  return (
    <div className="mb-5 flex flex-wrap items-center justify-between gap-3">
      <div>
        <p className="eyebrow">
          {eyebrow}
        </p>
        <h2 className="mt-1 text-2xl font-bold tracking-[-0.02em] text-slate-950">{title}</h2>
      </div>
      {onAdd && (
        <button
          onClick={onAdd}
          disabled={disabled}
          className="btn-ghost bg-white ring-1 ring-slate-200 disabled:cursor-not-allowed disabled:opacity-50"
        >
          {t("sectionHeader.add")}
        </button>
      )}
    </div>
  );
}
