import { useTranslation } from "react-i18next";

export default function LanguageSwitcher() {
  const { i18n, t } = useTranslation();
  const changeLang = (lng: "en" | "ko") => i18n.changeLanguage(lng);

  return (
    <div className="inline-flex items-center gap-1 text-slate-600">
      <button
        onClick={() => changeLang("en")}
        className={`rounded-full px-2.5 py-1 text-sm transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600 ${i18n.resolvedLanguage === "en" ? "bg-emerald-100 font-bold text-emerald-800" : "font-medium hover:text-slate-950"}`}
        aria-pressed={i18n.resolvedLanguage === "en"}
      >
        {t("lang.en")}
      </button>
      <span aria-hidden>·</span>
      <button
        onClick={() => changeLang("ko")}
        className={`rounded-full px-2.5 py-1 text-sm transition-colors focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600 ${i18n.resolvedLanguage === "ko" ? "bg-emerald-100 font-bold text-emerald-800" : "font-medium hover:text-slate-950"}`}
        aria-pressed={i18n.resolvedLanguage === "ko"}
      >
        {t("lang.ko")}
      </button>
    </div>
  );
}
