# Recallify

Turn a lecture PDF into a multiple-choice quiz or a set of flashcards. Answer a question, grade your recall and come back when the next review is due.

[Try Recallify](https://recallify.dev/) · [Architecture](docs/architecture.md) · [Generation benchmarks](docs/performance.md) · [Run locally](#local-development)

[![Backend CI](https://github.com/Hyowon-A/recallify/actions/workflows/backend-ci.yml/badge.svg?branch=main)](https://github.com/Hyowon-A/recallify/actions/workflows/backend-ci.yml)
[![Frontend CI](https://github.com/Hyowon-A/recallify/actions/workflows/frontend-ci.yml/badge.svg?branch=main)](https://github.com/Hyowon-A/recallify/actions/workflows/frontend-ci.yml)

## Live demo

<a href="https://youtu.be/Wrhy6g3bdos"><img src="docs/images/landing.webp" alt="Recallify landing page in dark mode — watch the demo on YouTube" width="800"></a>

[▶ Watch the full demo on YouTube](https://youtu.be/Wrhy6g3bdos) · [Try Recallify](https://recallify.dev/)

To try it without an account, answer the stack question on the landing page, switch to **Flashcard**, then select **Show answer**. The example works in your browser while the hosted API starts. This can take a few minutes after inactivity.

## Key features

- Organise sets by folder. Choose a PDF, difficulty and item count for each new set.
- Practise with multiple-choice questions or reveal a flashcard and rate your recall from **Again** to **Easy**.
- Track quiz scores and see which items are due for review.
- Sign in with email and password or Google. Copy a shared set into your own folder to study it independently.

## System architecture

The React client calls a single Spring Boot application. The API extracts text with PDFBox, sends text to Gemini and stores generated items and review state in PostgreSQL. It sends password-reset codes over SMTP. The client is hosted on Vercel, the API on Render and the database on Neon.

<img src="docs/images/system-architecture.svg" alt="System architecture: the user opens the React client, which calls the Spring Boot REST API over HTTPS. The API calls the Gemini API over HTTPS and PostgreSQL over JDBC with TLS." width="800">

[Follow a PDF from upload to first review](docs/architecture.md) through the four Java contexts, their public interfaces and the database tables.

## Tech stack

| Layer        | Tools                                                                            |
| ------------ | -------------------------------------------------------------------------------- |
| Client       | React 19, TypeScript, Vite, Tailwind CSS, TanStack Query, React Router, Recharts |
| API          | Java 25, Spring Boot 4.2, Spring Security, Spring Data JPA                       |
| Generation   | Apache PDFBox, Gemini, Lucene text analysis                                      |
| Storage      | PostgreSQL, Flyway                                                               |
| Verification | JUnit, ArchUnit, Testcontainers, Vitest, GitHub Actions                          |

## Engineering decisions

**Keep domain boundaries inside one deployable API.** Content coordinates generation and study through Java interfaces. ArchUnit checks these dependencies during tests. The modules share a process, so a slow generation request still consumes resources alongside ordinary reads.

**Separate a generation from a provider call.** A user spends one quota unit per accepted generation, even if the model needs multiple calls. The quota is 60 per user per UTC calendar month. A failed provider call can still consume that unit.

[Read the trade-offs](docs/engineering-decisions.md) around ownership, failure recovery and scheduling.

## Performance optimisation

Running two batches of ten in parallel cuts median generation time for a 20-question quiz from **19.5 s to 10.9 s** (44%), measured over ten runs per mode in December 2026. This covers the model calls and merging, not upload, PDF extraction or database writes.

Recallify checks for repeated questions across batches and requests a refill if needed. A ten-question quiz skips the model planning call. Flashcards use a separate prompt.

[See the per-run results and how to reproduce them](docs/performance.md), or measure the whole HTTP request, including PDF extraction and database writes.

## Testing strategy

The backend checks scheduling, generation behaviour, package boundaries and route permissions. Integration tests run against PostgreSQL 17 in Docker. The client tests token handling and review logic.

```bash
make test
npm --prefix frontend run lint
npm --prefix frontend run build
```

`make test` needs JDK 25, Docker and installed frontend dependencies. See [focused tests and dependency scans](docs/testing.md).

## CI/CD and deployment

<img src="docs/images/deployment.drawio.svg" alt="Deployment flow: a developer pushes a feature branch to GitHub and opens a PR to staging. GitHub Actions runs CI, and merging deploys to staging. A release PR from staging to main runs CI again, and production deploys from main. The frontend is hosted on Vercel, the backend on Render and PostgreSQL on Neon." width="800">

GitHub Actions checks changes by directory. The backend workflow builds the container and scans runtime dependencies. The frontend workflow audits production packages, lints, tests and builds the client. The [deployment guide](docs/deployment.md) separates these checks from Render's staging configuration and Vercel's frontend settings.

## Local development

Install Git, Make, Docker with Compose, and Node.js 22 with npm. Run these commands in a fresh checkout.

```bash
git clone https://github.com/Hyowon-A/recallify.git
cd recallify
cp backend/.env.example backend/.env
npm --prefix frontend ci
```

Set `GEMINI_API_KEY` in `backend/.env` to generate from PDFs. You can leave it empty to explore the landing demo. Keep `VITE_API_URL` unset locally so Vite proxies requests to the API.

```bash
make dev
```

Open [localhost:5173](http://localhost:5173). Compose starts the API on port 8080 and PostgreSQL on port 5433. Check [API readiness](http://localhost:8080/actuator/health/readiness) if startup takes a while. Stop Vite with Ctrl+C, then run `make down` to stop the containers and keep the database volume.

## Project structure

| Path                                                | Start here                                           |
| --------------------------------------------------- | ---------------------------------------------------- |
| [backend/](backend/README.md)                       | API routes, configuration and Maven commands         |
| [frontend/](frontend/README.md)                     | React pages, authentication and client configuration |
| [docs/](docs/architecture.md)                       | System diagrams and implementation notes             |
| [backend/benchmarks/](backend/benchmarks/README.md) | HTTP benchmark instructions                          |
| [.github/workflows/](.github/workflows/)            | CI definitions                                       |

## Future improvements

- Repeat the generation benchmark with a PDF that can be published alongside the results.
- Test recovery when the browser loses its connection after the server has saved a set.
