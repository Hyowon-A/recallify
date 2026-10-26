# Recallify Design System

Simple, direct, easy to navigate. Source of truth: `frontend/src/index.css` and `pages/Landing.tsx`.

| | Rule |
|---|---|
| **Layout** | Flat white header (logo left, avatar or login/signup right), one centered column `max-w-5xl`, one-line footer. No floating bars, no gradients, no glass. |
| **Navigation** | Logo goes home. Every page has one Back link to its parent (set → folder → dashboard). No hidden menus. |
| **Surfaces** | White card with a 1px slate border. No shadows. Hover changes the border color only. |
| **Radius** | Cards `rounded-2xl`, anything inside `rounded-xl`, buttons and badges `rounded-full`. |
| **Font** | Manrope only. Bold for titles. |
| **Color** | `slate` text, `emerald` brand. Red for errors. New/learn/due status colors, always labelled. |
| **Buttons** | `.btn-primary` (one per view) and `.btn-ghost`. Destructive: white pill with red border. |
| **Icons** | `lucide-react`, `aria-hidden` beside text. |
| **Lists** | Always `SkeletonGrid`, `EmptyState`, `ErrorState` from `components/PageState.tsx`. |
| **A11y** | Visible labels, emerald focus ring (built into `.btn-*`), `role="alert"` on errors, `motion-safe:` on animation. |
| **Strings** | i18next (`en`, `ko`). |

Shared code: `.btn-primary`, `.btn-ghost`, `.page-title`, `.eyebrow`, `.icon-tile`, `.surface-card`, `.field-shell`; `FolderCard`, `DeckCard`, `SectionHeader`, `PageState`.
