import { Link } from "react-router-dom";
import { useTranslation } from "react-i18next";

export default function Footer() {
  const { t } = useTranslation();
  return (
    <footer className="border-t border-ink-200 bg-paper">
      <div className="mx-auto flex w-full max-w-5xl items-center justify-between gap-4 px-4 py-4 text-sm text-ink-600 sm:px-6">
        <p>© {new Date().getFullYear()} Recallify</p>
        <div className="flex items-center gap-4">
          <Link
            to="/privacy"
            className="rounded-lg px-1 transition-colors hover:text-accent-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
          >
            {t("footer.privacy")}
          </Link>
          <a
            href="https://github.com/Hyowon-A/Recallify#"
            target="_blank"
            rel="noreferrer"
            className="rounded-lg px-1 transition-colors hover:text-accent-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
          >
            GitHub
          </a>
        </div>
      </div>
    </footer>
  );
}
