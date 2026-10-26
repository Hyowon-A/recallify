export default function Footer() {
  return (
    <footer className="border-t border-slate-200 bg-white">
      <div className="mx-auto flex w-full max-w-5xl items-center justify-between gap-4 px-4 py-4 text-sm text-slate-600 sm:px-6">
        <p>© {new Date().getFullYear()} Recallify</p>
        <a
          href="https://github.com/Hyowon-A/Recallify#"
          target="_blank"
          rel="noreferrer"
          className="rounded-lg px-1 transition-colors hover:text-emerald-700 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600"
        >
          GitHub
        </a>
      </div>
    </footer>
  );
}
