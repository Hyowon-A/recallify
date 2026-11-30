import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";

export type Deck = {
  id: string;
  title: string;
  count: number;
  isPublic?: boolean;
  type: "MCQ" | "FLASHCARD";
  isOwner: boolean;
  newC?: number;   // optional
  learn?: number; // optional
  due?: number;   // optional
  folderPublicId?: string;
};

export default function DeckCard({ deck }: { deck: Deck }) {
  const { i18n, t } = useTranslation();

  const isEnglish = i18n.language.startsWith("en");

  const unit = deck.type === "FLASHCARD" ? t("set.unit.flashcard") : t("set.unit.mcq");

  return (
    <Link
      to={`/sets/${deck.id}`}
      state={deck}
      className="surface-card flex flex-wrap items-center justify-between gap-x-6 gap-y-3 rounded-2xl px-5 py-4 transition-colors hover:border-accent-300 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
    >
      <div className="min-w-0 flex-1 basis-56">
        <div className="truncate text-lg font-bold tracking-tight text-ink-900" title={deck.title}>
          {deck.title}
        </div>
        <p className="mt-0.5 text-sm text-ink-600">
          {deck.isPublic ? (
            <span className="font-semibold text-accent-700">{t("set.visibility.public")}</span>
          ) : (
            <span>{t("set.visibility.private")}</span>
          )}
          {" · "}
          {!isEnglish
            ? `${deck.count}${unit}`
            : `${deck.count} ${unit}${deck.count !== 1 ? "s" : ""}`}
        </p>
      </div>

      {deck.isOwner === true && (
        <div className="flex shrink-0 gap-2 text-xs font-semibold">
          <span className="rounded-full ring-1 ring-inset ring-ink-300 px-3 py-1.5 text-ink-700">
            {t("set.status.new")} {deck.newC}
          </span>
          <span className="rounded-full bg-accent-100 px-3 py-1.5 text-accent-900">
            {t("set.status.learn")} {deck.learn}
          </span>
          <span className="rounded-full bg-accent-700 px-3 py-1.5 text-paper">
            {t("set.status.due")} {deck.due}
          </span>
        </div>
      )}
    </Link>
  );
}
