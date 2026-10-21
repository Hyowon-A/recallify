import { useState } from "react";
import { useTranslation } from "react-i18next";
import {
  ArrowRight,
  Check,
  FileText,
  FolderOpen,
  Layers,
  ListChecks,
  RotateCcw,
  Sparkles,
  X,
} from "lucide-react";

type Props = { onGetStarted: () => void };

const focusRing =
  "focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-emerald-600";

// Illustrative review gaps: each one longer than the last.
const INTERVALS = [1, 3, 7, 16, 35];

function Demo() {
  const { t } = useTranslation();
  const [mode, setMode] = useState<"mcq" | "card">("mcq");
  const [picked, setPicked] = useState<number | null>(null);
  const [revealed, setRevealed] = useState(false);
  const [graded, setGraded] = useState(false);
  const options = [1, 2, 3, 4].map((n) => t(`landing.demoOpt${n}`));
  const correct = 1;
  const grades = ["again", "hard", "good", "easy"];

  const reset = () => {
    setPicked(null);
    setRevealed(false);
    setGraded(false);
  };

  return (
    <div className="surface-card mx-auto grid max-w-5xl grid-cols-1 items-stretch gap-3 rounded-[32px] p-3 md:grid-cols-[0.85fr_auto_1.15fr]">
      {/* Source PDF */}
      <div className="rounded-[24px] border border-slate-200 bg-white p-5 text-left">
        <div className="flex items-center justify-between text-xs font-semibold text-slate-500">
          <span className="flex items-center gap-2">
            <FileText aria-hidden className="h-4 w-4 text-rose-500" />
            {t("landing.demoSource")}
          </span>
          <span>p. 3</span>
        </div>
        <div aria-hidden className="mt-5 space-y-2.5">
          <div className="h-2.5 w-2/3 rounded-full bg-slate-200" />
          <div className="h-2 w-full rounded-full bg-slate-100" />
          <div className="h-2 w-11/12 rounded-full bg-slate-100" />
        </div>
        <p className="my-4 rounded-lg bg-lime-200/70 px-2 py-1.5 text-sm font-medium leading-6 text-slate-800">
          {t("landing.demoHighlight")}
        </p>
        <div aria-hidden className="hidden space-y-2.5 sm:block">
          <div className="h-2 w-full rounded-full bg-slate-100" />
          <div className="h-2 w-4/5 rounded-full bg-slate-100" />
          <div className="h-2 w-11/12 rounded-full bg-slate-100" />
          <div className="h-2 w-3/5 rounded-full bg-slate-100" />
        </div>
      </div>

      <div aria-hidden className="grid place-items-center">
        <span className="grid h-10 w-10 rotate-90 place-items-center rounded-full bg-slate-900 text-white md:rotate-0">
          <ArrowRight className="h-4 w-4" />
        </span>
      </div>

      {/* Generated output */}
      <div className="rounded-[24px] bg-[linear-gradient(180deg,_#f9fdf9,_#eef8f0)] p-5 text-left">
        <div className="flex flex-wrap items-center justify-between gap-3">
          <p className="flex items-center gap-2 text-xs font-bold uppercase tracking-[0.18em] text-emerald-700">
            <Sparkles aria-hidden className="h-4 w-4" />
            {t("landing.demoGenerated")}
          </p>
          <div className="flex rounded-full bg-white p-1 text-sm font-semibold soft-ring">
            {(["mcq", "card"] as const).map((m) => (
              <button
                key={m}
                type="button"
                aria-pressed={mode === m}
                onClick={() => {
                  setMode(m);
                  reset();
                }}
                className={`rounded-full px-4 py-1.5 transition-colors ${focusRing} ${
                  mode === m ? "bg-slate-900 text-white" : "text-slate-600 hover:text-slate-900"
                }`}
              >
                {t(m === "mcq" ? "landing.demoMcq" : "landing.demoCard")}
              </button>
            ))}
          </div>
        </div>

        <div className="mt-4 rounded-[20px] bg-white p-5 soft-ring">
          <p className="brand-font text-lg font-bold leading-snug text-slate-900">{t("landing.demoQuestion")}</p>

          {mode === "mcq" ? (
            <div className="mt-4 space-y-2.5">
              {options.map((label, i) => {
                const state =
                  picked === null ? "idle" : i === correct ? "right" : i === picked ? "wrong" : "dim";
                return (
                  <button
                    key={label}
                    type="button"
                    disabled={picked !== null}
                    onClick={() => setPicked(i)}
                    className={`flex w-full items-center justify-between gap-3 rounded-2xl border px-4 py-3 text-left text-sm font-medium transition-colors ${focusRing} ${
                      state === "right"
                        ? "border-emerald-400 bg-emerald-50 text-emerald-900"
                        : state === "wrong"
                          ? "border-rose-300 bg-rose-50 text-rose-900"
                          : state === "dim"
                            ? "border-slate-200 text-slate-500"
                            : "border-slate-200 text-slate-700 hover:border-emerald-300 hover:bg-emerald-50/50"
                    }`}
                  >
                    {label}
                    {state === "right" && <Check aria-hidden className="h-4 w-4 shrink-0" />}
                    {state === "wrong" && <X aria-hidden className="h-4 w-4 shrink-0" />}
                  </button>
                );
              })}
            </div>
          ) : revealed ? (
            <div className="mt-4">
              <p className="rounded-2xl bg-emerald-50 px-4 py-3 text-sm font-medium leading-6 text-emerald-900">
                {t("landing.demoAnswer")}
              </p>
              <div className="mt-4 grid grid-cols-4 gap-2">
                {grades.map((g) => (
                  <button
                    key={g}
                    type="button"
                    disabled={graded}
                    onClick={() => setGraded(true)}
                    className={`rounded-xl border border-slate-200 px-1 py-2.5 text-xs font-semibold text-slate-700 transition-colors hover:border-emerald-300 hover:bg-emerald-50 disabled:opacity-50 ${focusRing}`}
                  >
                    {t(`study.label.${g}`)}
                  </button>
                ))}
              </div>
            </div>
          ) : (
            <button
              type="button"
              onClick={() => setRevealed(true)}
              className={`mt-4 w-full rounded-2xl border border-dashed border-slate-300 px-4 py-6 text-sm font-semibold text-slate-600 transition-colors hover:border-emerald-400 hover:text-emerald-800 ${focusRing}`}
            >
              {t("landing.demoShow")}
            </button>
          )}

          <div aria-live="polite" className="min-h-[2.75rem]">
            {(picked !== null || graded) && (
              <div className="mt-4 flex items-center justify-between gap-3">
                <p className="text-sm font-medium text-slate-700">
                  {graded
                    ? t("landing.demoScheduled")
                    : picked === correct
                      ? t("landing.demoRight")
                      : t("landing.demoWrong")}
                </p>
                <button
                  type="button"
                  onClick={reset}
                  className={`flex shrink-0 items-center gap-1.5 rounded-full px-3 py-2 text-sm font-semibold text-emerald-800 hover:bg-emerald-50 ${focusRing}`}
                >
                  <RotateCcw aria-hidden className="h-3.5 w-3.5" />
                  {t("landing.demoRetry")}
                </button>
              </div>
            )}
          </div>
        </div>
      </div>
    </div>
  );
}

export default function Landing({ onGetStarted }: Props) {
  const { i18n, t } = useTranslation();
  const isEnglish = i18n.language.startsWith("en");
  const steps = [1, 2, 3].map((n) => [t(`landing.howTitle${n}`), t(`landing.howSub${n}`)]);
  const cell = "surface-card rounded-[28px] p-6";
  const iconTile = "grid h-11 w-11 place-items-center rounded-2xl";
  const brandWord = (
    <span className="text-emerald-600">Recallify</span>
  );

  return (
    <div className="space-y-20 pb-12 md:space-y-28">
      {/* Hero */}
      <section className="mx-auto max-w-6xl px-1 pt-4 text-center md:pt-10">
        <h1 className="brand-font mx-auto max-w-4xl text-balance text-[clamp(2.5rem,6.5vw,4.75rem)] font-bold leading-[1.02] tracking-[-0.035em] text-slate-950">
          {isEnglish ? (
            <>
              {t("landing.heroTitle")} {brandWord}
            </>
          ) : (
            <>
              {brandWord}
              {t("landing.heroTitle.part1")} {t("landing.heroTitle.part2")}
            </>
          )}
        </h1>
        <p className="mx-auto mt-6 max-w-2xl text-lg leading-8 text-slate-600">
          {t("landing.heroSub.part1")}
          <span className="font-semibold text-slate-900">{t("landing.heroSub.highlight")}</span>
          {t("landing.heroSub.part2")}
        </p>
        <div className="mt-8 flex flex-wrap items-center justify-center gap-3">
          <button
            onClick={onGetStarted}
            className={`group flex items-center gap-2 rounded-full bg-slate-900 px-7 py-3.5 font-semibold text-white shadow-lg shadow-slate-900/15 transition hover:bg-emerald-800 ${focusRing}`}
          >
            {t("landing.getStarted")}
            <ArrowRight aria-hidden className="h-4 w-4 transition-transform motion-safe:group-hover:translate-x-0.5" />
          </button>
          <a
            href="#how"
            className={`rounded-full px-6 py-3.5 font-semibold text-slate-700 transition hover:bg-white/80 hover:text-slate-950 ${focusRing}`}
          >
            {t("landing.how")}
          </a>
        </div>
        <p className="mt-12 text-sm font-medium text-slate-500">{t("landing.demoTry")}</p>
        <div className="mt-4">
          <Demo />
        </div>
      </section>

      {/* Feature bento */}
      <section className="mx-auto max-w-6xl px-1">
        <h2 className="brand-font max-w-2xl text-balance text-3xl font-bold tracking-[-0.02em] text-slate-950 md:text-4xl">
          {t("landing.featTitle")}
        </h2>
        <div className="mt-8 grid grid-cols-1 gap-4 md:grid-cols-3">
          <div className={cell}>
            <div className="flex gap-2">
              <span className={`${iconTile} bg-emerald-100 text-emerald-800`}>
                <ListChecks aria-hidden className="h-5 w-5" />
              </span>
              <span className={`${iconTile} bg-lime-100 text-lime-800`}>
                <Layers aria-hidden className="h-5 w-5" />
              </span>
            </div>
            <h3 className="mt-5 text-xl font-bold tracking-tight text-slate-900">{t("landing.f1Title")}</h3>
            <p className="mt-2 leading-7 text-slate-600">{t("landing.f1Body")}</p>
          </div>

          <div className={`${cell} text-white md:flex md:flex-col`} style={{ background: "#0f2a20" }}>
            <h3 className="text-xl font-bold tracking-tight">{t("landing.f2Title")}</h3>
            <p className="mt-2 leading-7 text-emerald-50/80">{t("landing.f2Body")}</p>
            <div aria-hidden className="mt-8 flex items-center md:mt-auto">
              {INTERVALS.map((day, i) => (
                <div key={day} className={`flex items-center ${i ? "flex-1" : ""}`} style={i ? { flexGrow: day - INTERVALS[i - 1] } : undefined}>
                  {i > 0 && <span className="h-px flex-1 bg-lime-300/40" />}
                  <span className="shrink-0 rounded-full bg-lime-300 px-2.5 py-1 text-xs font-bold text-emerald-950">
                    {t("landing.dayShort", { n: day })}
                  </span>
                </div>
              ))}
            </div>
          </div>

          <div className={cell}>
            <span className={`${iconTile} bg-amber-100 text-amber-800`}>
              <FolderOpen aria-hidden className="h-5 w-5" />
            </span>
            <h3 className="mt-5 text-xl font-bold tracking-tight text-slate-900">{t("landing.f3Title")}</h3>
            <p className="mt-2 leading-7 text-slate-600">{t("landing.f3Body")}</p>
          </div>

        </div>
      </section>

      {/* How it works */}
      <section id="how" className="mx-auto max-w-6xl scroll-mt-32 px-1">
        <h2 className="brand-font text-3xl font-bold tracking-[-0.02em] text-slate-950 md:text-4xl">{t("landing.how")}</h2>
        <ol className="mt-10 grid grid-cols-1 gap-8 sm:grid-cols-3 sm:gap-6">
          {steps.map(([title, body], i) => (
            <li key={i} className="relative">
              <div className="flex items-center gap-4">
                <span className="brand-font grid h-11 w-11 shrink-0 place-items-center rounded-full bg-emerald-600 font-bold text-white">
                  {i + 1}
                </span>
                {i < steps.length - 1 && <span aria-hidden className="hidden h-px flex-1 bg-emerald-600/25 sm:block" />}
              </div>
              <h3 className="mt-5 text-lg font-bold tracking-tight text-slate-900">{title}</h3>
              <p className="mt-2 leading-7 text-slate-600">{body}</p>
            </li>
          ))}
        </ol>
      </section>

      {/* Closing CTA */}
      <section
        className="mx-auto flex max-w-6xl flex-col items-center gap-6 rounded-[36px] px-6 py-14 text-center text-white md:py-20"
        style={{ background: "radial-gradient(circle at 50% 0%, #1f7a55, #0f2a20 70%)" }}
      >
        <h2 className="brand-font max-w-3xl text-balance text-3xl font-bold leading-tight tracking-[-0.02em] md:text-5xl">
          {t("landing.ctaTitle")}
        </h2>
        <p className="max-w-xl text-lg leading-8 text-emerald-50/80">{t("landing.ctaSub")}</p>
        <button
          onClick={onGetStarted}
          className="flex items-center gap-2 rounded-full bg-lime-300 px-8 py-4 font-semibold text-emerald-950 transition hover:bg-lime-200 focus-visible:outline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-lime-300"
        >
          {t("landing.getStarted")}
          <ArrowRight aria-hidden className="h-4 w-4" />
        </button>
      </section>
    </div>
  );
}
