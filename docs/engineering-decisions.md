# Engineering decisions

[Architecture](architecture.md) · [Tests](testing.md)

## One application with four contexts

Creating a quiz involves ownership, provider calls, quota accounting and scheduling. The [content services](../backend/src/main/java/com/andy/recallify/content/service/) coordinate those steps through Java interfaces. A single application keeps local setup small and lets tests exercise the entire request against one database.

The trade-off is shared capacity. A burst of model calls uses the same application resources as folder reads. [ArchUnit](../backend/src/test/java/com/andy/recallify/ContextBoundaryTest.java) catches forbidden dependencies at build time. It cannot isolate CPU or memory. A shared semaphore admits two concurrent generation or PDF extraction requests per API instance. Each account gets one at a time. Additional requests wait up to 20 seconds, then receive HTTP 503 before monthly quota accounting. Each quiz can still run two Gemini batches in parallel. Multiple replicas would need shared coordination to preserve the same global limit.

## Public links and ownership

[ContentSetLookupService](../backend/src/main/java/com/andy/recallify/content/service/ContentSetLookupService.java) resolves a public UUID to an internal numeric ID. A UUID makes a stable URL, but a recipient can forward it. The service checks access separately.

For example, a signed-in reader can retrieve questions from a public set. Updating the item's review state requires ownership. [Copying the set](../backend/src/main/java/com/andy/recallify/content/service/SetService.java) gives the reader a private copy in a folder they own. This duplicates rows but lets each owner edit and review independently.

## Billing a generation

One 20-question quiz can involve planning, two batches, a refill and provider retries. [GeminiRequestLimiter](../backend/src/main/java/com/andy/recallify/generation/service/GeminiRequestLimiter.java) charges one unit per accepted generation. The [repository update](../backend/src/main/java/com/andy/recallify/identity/repository/UserRepository.java) checks the monthly limit and changes the counter in the same SQL operation. Two simultaneous requests cannot both claim the final unit.

The user sees a predictable allowance, while provider cost varies with the amount of work. The counter rolls over on the first charge of a new UTC month. Provider failures after charging still count. Setting `GENERATION_ENABLED=false` rejects new generations before charging once the application restarts.

## Recovering from incomplete generation

[CreateModal](../frontend/src/components/CreateModal.tsx) creates a private set first. Once it receives an ID, it can attempt `DELETE /api/set/delete/{setId}` if generation fails. This keeps the two calls simple and avoids holding a database transaction across browser requests.

Cleanup depends on the client. A closed tab may leave an unfinished set. A lost success response can also cause the client to request deletion of a completed set. A useful follow-up would be to persist a generation status and check it before retrying or deleting.

## Keeping the demo responsive

The [landing example](../frontend/src/pages/Landing.tsx) uses local state and a fixed question. Visitors can answer it while the API wakes up, even without a Gemini key. The example demonstrates the review controls. Only authenticated study sessions save progress. See [readiness behaviour](deployment.md#readiness-and-cold-starts).
