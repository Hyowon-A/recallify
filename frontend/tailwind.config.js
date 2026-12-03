import plugin from "tailwindcss/plugin.js";

// The whole UI uses three colors. Every shade below is a mix of them, and dark
// mode (from the browser/OS setting) swaps paper and ink. theme.colors is
// replaced, not extended, so Tailwind's stock palettes (red-500 etc.) don't exist.
const PAPER = "#fbfcfa";
const INK = "#12211c";
const ACCENT = "#12b981"; // the logo's green

const SHADES = ["50", "100", "200", "300", "400", "500", "600", "700", "800", "900", "950"];
// Neutral: share of ink mixed into paper.
const INK_T = [0.04, 0.08, 0.14, 0.26, 0.45, 0.65, 0.72, 0.8, 0.87, 0.94, 1];
// Accent: below 500 mixes into paper, above 500 mixes toward ink.
const ACCENT_T = [0.07, 0.14, 0.26, 0.42, 0.66, 0, 0.18, 0.38, 0.52, 0.66, 0.8];

const hex = (h) => [1, 3, 5].map((i) => parseInt(h.slice(i, i + 2), 16));
const mix = (a, b, t) => hex(a).map((v, i) => Math.round(v + (hex(b)[i] - v) * t)).join(" ");

function vars(paper, ink) {
  const v = { "--paper": mix(paper, paper, 0) };
  SHADES.forEach((s, i) => {
    v[`--ink-${s}`] = mix(paper, ink, INK_T[i]);
    v[`--accent-${s}`] = i < 5 ? mix(paper, ACCENT, ACCENT_T[i]) : mix(ACCENT, ink, ACCENT_T[i]);
  });
  return v;
}

const ref = (name) => `rgb(var(--${name}) / <alpha-value>)`;
const scale = (name) => Object.fromEntries(SHADES.map((s) => [s, ref(`${name}-${s}`)]));

/** @type {import('tailwindcss').Config} */
export default {
  content: ["./index.html", "./src/**/*.{js,ts,jsx,tsx}"],
  theme: {
    colors: {
      transparent: "transparent",
      current: "currentColor",
      inherit: "inherit",
      paper: ref("paper"),
      ink: scale("ink"),
      accent: scale("accent"),
    },
    // Stock shadows are black; tint them with ink instead.
    boxShadow: {
      DEFAULT: "0 1px 3px 0 rgb(var(--ink-950) / 0.1), 0 1px 2px -1px rgb(var(--ink-950) / 0.1)",
      none: "none",
    },
  },
  plugins: [
    plugin(({ addBase }) =>
      addBase({
        ":root": vars(PAPER, INK),
        "@media (prefers-color-scheme: dark)": { ":root": vars(INK, PAPER) },
      }),
    ),
  ],
};
