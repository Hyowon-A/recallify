# Recallify frontend

React client: landing page, sign-in, folders and sets, PDF generation, quizzes and flashcard review.

React 19 · TypeScript · Vite · Tailwind CSS · TanStack Query · React Router · Recharts

[Interactive demo](../README.md#live-demo) · [Generation sequence](../docs/architecture.md) · [Server readiness](../docs/deployment.md#readiness-and-cold-starts)

## Run locally

Start the backend first (`cd ../backend && make up`), then:

```bash
npm install
npm run dev     # http://localhost:5173, proxies /api and /actuator/health/readiness to localhost:8080
```

| Command | Does |
| --- | --- |
| `npm run dev` | Dev server |
| `npm run lint` | ESLint |
| `npm test` | Vitest (`src/*.test.ts`); one file: `npx vitest run src/jwt.test.ts` |
| `npm run build` | Type-check and build to `dist/` |
| `npm run preview` | Serve the production build |

## Configuration

Copy `.env.example` to `.env`:

| Variable | Purpose |
| --- | --- |
| `VITE_API_URL` | Backend origin, without `/api`. Leave unset locally to use the dev proxy. |
| `VITE_GOOGLE_CLIENT_ID` | Google sign-in; same client ID as the backend's `GOOGLE_CLIENT_ID`. Leave empty to hide the button. |

For Google sign-in, add each frontend origin (including `http://localhost:5173`) to the OAuth client's authorized JavaScript origins.

## Code layout

```text
src/
  App.tsx        routes, auth shell, login and profile modals
  api.ts         getJson() and shared queries (useFolders)
  auth.ts        tokens in localStorage, fetchWithAuth() with refresh-on-401
  srs.ts         spaced-repetition helpers (tested in srs.test.ts)
  index.css      Tailwind layers and shared classes (.btn-*, .back-link, .page-title)
  pages/         one file per route
  components/    modals, cards, SetPreview, StudyHeader, PageState
```

## Routes

| Route | Page |
| --- | --- |
| `/` | Landing |
| `/dashboard` | Your folders |
| `/folders/:folderPublicId` | Sets in a folder |
| `/sets/:setId` | Set details, score history, start studying |
| `/sets/:setId/{MCQ,Flashcard}/edit` | Edit a set (`EditSet.tsx`) |
| `/learn/{MCQ,Flashcard}/:setId` | Quiz or flashcard review |
| `/privacy` | Privacy notice (public) |

Everything except `/` and `/privacy` needs sign-in. `/library` and `/create` redirect to the dashboard; unknown routes go to `/`.

## How things work

- **Data:** pages load through TanStack Query, so returning to a page shows cached data at once and refreshes in the background. After a change, invalidate the affected keys (`["folders"]`, `["folderSets", id]`, `["set", id]`). Logout clears the cache.
- **Auth:** access token (15 min) and refresh token (7 days) live in `localStorage`. `fetchWithAuth()` adds the bearer token, refreshes an expired one first, and retries once after a 401.
- **Theme:** three colors only: paper, ink, and the logo green as accent. Every shade is mixed from them in `tailwind.config.js`, which replaces Tailwind's palette, so `red-500` and friends don't exist. Dark mode follows the browser setting by swapping paper and ink.
- **Text:** English only, written inline. Use "set" (not "deck"), sentence case, and `...` for ellipses.
- **Loading and errors:** use `PageSkeleton`, `EmptyState` and `ErrorState` from `components/PageState.tsx`. Show errors in the page, never `alert()`.

## Deploy

Vercel builds the app; `vercel.json` sends every path to `index.html` so deep links work. Set `VITE_API_URL` to the backend origin, and add the deployed origin to the backend's `CORS_ORIGINS`.
