# Recallify Design System

Simple, consistent, easy to navigate. Source of truth: `frontend/tailwind.config.js` (colors), `frontend/src/index.css` (shared classes) and `frontend/src/components/`.

## Color

Three colors, nothing else. Every shade is mixed from them, and Tailwind's own palette is removed, so `red-500` and similar classes don't exist.

| Token | Light | Role |
| --- | --- | --- |
| `paper` | `#fbfcfa` | Cards, header, text on dark fills |
| `ink` | `#12211c` | Text, borders, neutral fills (`ink-50` page background → `ink-950` full strength) |
| `accent` | `#12b981` | The logo green: brand, links, focus, correct answers |

Dark mode follows the browser setting by swapping paper and ink, using the same three values.

| Meaning | Treatment |
| --- | --- |
| Correct, go, brand | Accent: `accent-50` tint with `accent-900` text, or `accent-700` for links |
| Error, stop, delete | Full ink: `ink-950` text on an `ink-100` box with an `ink-300` border |
| Wrong answer | `ink-950` border, `ink-100` fill, struck through, plus an X icon |
| Set status | New: ink outline · Learn: `accent-100` tint · Due: solid `accent-700`. Always labelled. |
| Public / private | Plain text; "Public" in semibold `accent-700`, "Private" in `ink-600` |

Text contrast meets WCAG AA in both themes.

## Rules

| | Rule |
| --- | --- |
| **Layout** | Paper header (logo left, avatar or log in/sign up right), one column `max-w-5xl`, one-line footer. Page content is left-aligned. Long reading text (Privacy) is capped at `max-w-2xl`. |
| **Navigation** | The logo goes home. Every page below the dashboard has a `.back-link` above its title that names where it goes: "Back to folders", "Back to folder", "Back to set". No hidden menus. New pages open at the top; Back restores the scroll position. |
| **Surfaces** | `.surface-card`: paper with a 1px `ink-200` border. No shadows, no gradients. Hover changes the border to `accent-300` only. |
| **Radius** | Cards `rounded-2xl`, anything inside `rounded-xl`, buttons and pills `rounded-full`. |
| **Type** | Manrope only. `.page-title` for every page heading. Sentence case everywhere. No all-caps labels and no eyebrow text above headings. |
| **Buttons** | `.btn-primary` (one per view: ink fill, accent on hover), `.btn-outline` (secondary and destructive actions, always labelled, e.g. "Delete set"), `.btn-ghost` (low-emphasis text actions), `.btn-close` (the X in dialogs). The only solid destructive button is the confirm in the delete dialog. |
| **Dialogs** | Native `<dialog>`. Escape closes it, as does the X on form dialogs (sign-in, profile, new set). The main button sits on the right. Delete titles read `Delete set "X"?` / `Delete folder "X"?`. |
| **Loading** | `PageSkeleton` replaces the whole page on a first visit: placeholder bars only, no titles or buttons. Pages you've visited show cached data at once and refresh quietly. |
| **Empty and error** | `EmptyState`: a short title without a full stop, plus one hint line. `ErrorState` (or an inline `role="alert"` box) inside the page. Never `alert()`. |
| **Same content, same look** | Questions and cards use `SetPreview` on the set page and in the editor; both study modes use `StudyHeader`. |
| **Icons** | `lucide-react`, `aria-hidden` beside text. Icon-only buttons need an `aria-label`. |
| **A11y** | Visible labels, accent focus ring (built into the shared classes), `role="alert"` on errors, `motion-safe:` on animation. Never rely on color alone: correct and wrong answers also get an icon. |
| **Words** | English, written inline. "Set", never "deck". Three dots `...`, not `…`. Buttons say what they do ("Save changes", "New set"). |

## Shared code

- **Classes** (`index.css`): `.btn-primary`, `.btn-outline`, `.btn-ghost`, `.btn-close`, `.back-link`, `.page-title`, `.icon-tile`, `.surface-card`, `.field-shell`
- **Components** (`components/`): `PageState` (`PageSkeleton`, `SkeletonGrid`, `EmptyState`, `ErrorState`), `SetPreview`, `StudyHeader`, `SectionHeader`, `FolderCard`, `DeckCard`, `SetDeleteModal`
