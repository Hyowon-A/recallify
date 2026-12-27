# From lecture notes to review

[Overview](../README.md) · [Engineering decisions](engineering-decisions.md) · [Performance](performance.md)

## Module boundaries

The API runs as one Spring Boot process. Arrows below show Java dependencies between contexts. Calls within the process do not cross a network.

<img src="images/backend-modular-monolith.drawio.svg" alt="Dependencies between the four backend contexts: Content calls Generation through GenerationApi and Study through StudyProgressApi and ScoreApi. Generation calls Identity through IdentityUserLookup." width="700">

| Context | What it owns | Entry point |
| --- | --- | --- |
| Content | Folders, sets, ownership checks, item parsing and persistence | [McqService](../backend/src/main/java/com/andy/recallify/content/service/McqService.java) |
| Generation | PDF extraction, model calls, duplicate detection and quota policy | [GenerationApiService](../backend/src/main/java/com/andy/recallify/generation/service/GenerationApiService.java) |
| Identity | Accounts, authentication, password reset and the stored generation counter | [IdentityUserLookupService](../backend/src/main/java/com/andy/recallify/identity/service/IdentityUserLookupService.java) |
| Study | Review state, intervals and quiz score records | [StudyProgressService](../backend/src/main/java/com/andy/recallify/study/service/StudyProgressService.java) |

[Shared infrastructure](../backend/src/main/java/com/andy/recallify/shared/) handles authentication filters, rate limits and error responses. [ContextBoundaryTest](../backend/src/test/java/com/andy/recallify/ContextBoundaryTest.java) checks references to other contexts’ internal packages and forbids Study from depending on Content. For example, [SetScoreService](../backend/src/main/java/com/andy/recallify/content/service/SetScoreService.java) resolves the set before calling `ScoreApi`. Study can record a score without loading a Content entity.

## Creating a 20-question quiz

The example assumes a signed-in owner and enough text for topic planning. The browser makes two HTTP requests. The second stays open until generation and persistence finish.

```mermaid
sequenceDiagram
    participant UI as React
    participant C as Content
    participant G as Generation
    participant M as Gemini
    participant S as Study
    UI->>C: POST /api/set/create
    C-->>UI: New set UUID
    UI->>C: POST /api/mcq/generate-from-pdf
    C->>C: Resolve UUID and check ownership
    C->>G: Extract PDF text and request 20 MCQs
    G->>G: Charge one generation via Identity
    G->>M: Plan topics from numbered segments
    M-->>G: Topic ranges
    par Batch one
        G->>M: Request 10 questions
        M-->>G: First batch
    and Batch two
        G->>M: Request 10 questions
        M-->>G: Second batch
    end
    G->>G: Merge and remove duplicates
    opt Fewer than 20 unique questions
        G->>M: Request a refill
        M-->>G: Additional candidates
    end
    G-->>C: JSON for 20 questions
    C->>C: Parse and save items
    C->>S: Initialise progress for saved IDs
    S-->>C: Progress saved
    C-->>UI: Set UUID
```

- [CreateModal](../frontend/src/components/CreateModal.tsx) posts `file`, `setId`, `count` and `level` as multipart form data. The folder ID used to create a set is numeric. The returned set ID is a UUID.
- [PdfUploadService](../backend/src/main/java/com/andy/recallify/generation/service/PdfUploadService.java) reads up to 50 pages and returns at most 60,000 characters. The [multipart limits](../backend/src/main/resources/application.yml) allow 5 MB per file and 6 MB for the entire request including form fields. Use a PDF with selectable text. This path has no OCR stage.
- [GeminiService](../backend/src/main/java/com/andy/recallify/generation/service/GeminiService.java) skips model planning for a single batch or a single text segment. If planning cannot supply usable ranges, it can divide segments locally. Insufficient unique questions after refill cause a generation error.
- [FlashcardService](../backend/src/main/java/com/andy/recallify/content/service/FlashcardService.java) uses `POST /api/flashcard/generate-from-pdf`. The flashcard prompt bypasses the MCQ planning, parallel batch and refill steps.

## What persists

The [Flyway baseline](../backend/src/main/resources/db/migration/V1__baseline.sql) uses numeric foreign keys. Folders and sets also carry unique public UUIDs. The diagram shows every table in that baseline. Select it to view it full size.

<a href="images/erd_v1.svg"><img src="images/erd_v1.svg" alt="Database schema: users own folders, sets, scores and password reset codes. Folders contain sets. Sets contain MCQs and flashcards and record scores. Each MCQ and flashcard links to its own spaced-repetition row." width="100%"></a>

Each item has at most one scheduling row. Copying a public set creates new items with their own progress. A quiz score belongs to a user and a set. The API can return a caller's score history without mixing in other users’ attempts.

## First review

Suppose a new flashcard gets **Good**. [SrsScheduler](../backend/src/main/java/com/andy/recallify/study/service/SrsScheduler.java) assigns 24 hours. A second consecutive **Good** gives 144 hours. Subsequent successful reviews use the previous interval and ease, capped at 1,440 hours. The [client](../frontend/src/srs.ts) estimates the interval for display. The backend computes and persists the result when the owner submits the grade.
