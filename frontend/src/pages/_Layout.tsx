import { Link, ScrollRestoration } from "react-router-dom";
import Footer from "../components/Footer";
import { useTranslation } from "react-i18next";

type User = { name: string; email: string } | null;

export default function Layout({
  user,
  onOpenLogin,
  onOpenSignup,
  onOpenProfile,
  children,
}: {
  user: User;
  onOpenLogin: () => void;
  onOpenSignup: () => void;
  onOpenProfile: () => void;
  children: React.ReactNode;
}) {
  const { t } = useTranslation();

  return (
    <div className="flex min-h-dvh flex-col">
      <ScrollRestoration />
      <header className="sticky top-0 z-30 border-b border-ink-200 bg-paper">
        <div className="mx-auto flex h-16 w-full max-w-5xl items-center justify-between gap-4 px-4 sm:px-6">
          <Link
            to={user ? "/dashboard" : "/"}
            className="rounded-lg text-2xl font-bold tracking-tight text-accent-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
          >
            Recallify
          </Link>
          {user ? (
            <button
              onClick={onOpenProfile}
              aria-label={t("profile.profile")}
              className="grid h-11 w-11 shrink-0 cursor-pointer place-items-center rounded-full bg-accent-700 text-sm font-bold text-paper transition-colors hover:bg-accent-800 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-accent-600"
            >
              {user.name?.[0]?.toUpperCase() ?? "U"}
            </button>
          ) : (
            <nav className="flex items-center gap-2">
              <button onClick={onOpenLogin} className="btn-ghost">
                {t("landing.login")}
              </button>
              <button onClick={onOpenSignup} className="btn-primary">
                {t("landing.signup")}
              </button>
            </nav>
          )}
        </div>
      </header>

      <main className="mx-auto w-full max-w-5xl flex-1 px-4 py-8 sm:px-6">{children}</main>

      <Footer />
    </div>
  );
}
