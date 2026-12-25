# Yomira Home Experience Plan

**Document status:** Product and UX planning with an initial implementation foundation  
**Decision authority:** Nyx  
**Scope:** Home information architecture, personalized discovery, availability-aware recommendations, loading/performance behavior, and protection of the reading experience.  
**Implementation status:** The broader Home experience remains planned. The initial local Continue Reading foundation is implemented separately; the described recommendation system, metadata integrations, and resource scheduler are not implied to be complete.

> This document records the Home direction agreed in product discussions. It complements [Yomira Product Context and Roadmap](./yomira-product-context-and-roadmap.md); it does not replace Mihon's existing reader behavior or the Source Health contracts. Where a detail is described as a proposal or open design item, it must be validated against the current Mihon codebase before implementation.

## 1. Product intent

Home should feel like a personal manga discovery surface, not merely a launch screen for the Library.

Its purpose is to help the user answer:

- What should I continue reading?
- What new manga is likely to fit my interests?
- What has changed in titles I follow?
- What interesting titles exist beyond my established taste?
- Can I actually read a recommended title through a source available in my current installation?

Home must remain useful on slow or unreliable Wi-Fi and must never make the core reading experience slower or less reliable. The reader is the product's foundation; discovery and intelligence are supporting capabilities.

## 2. Home information architecture

The following sections are the agreed product direction. Their final order, visual treatment, and visibility rules should be refined through UI design and testing.

1. **Picked for You** — a compact, high-confidence selection based on the user's reading profile and titles with a verified reading path.
2. **Because You Read** — related stories with a clear relationship to a title, genre, theme, author, artist, or other useful signal.
3. **Continue Reading** — in-progress titles and a fast route back to the next unread chapter.
4. **Your Reading Updates** — relevant new-chapter information for followed/library titles, distinguishing confirmed updates from failed or incomplete checks.
5. **Trending / Explore Beyond Your Taste** — popular or currently notable titles presented as a discovery signal, not as proof of personal relevance.
6. **Hidden Gems** — less prominent or less popular titles that match the user's interests or offer a useful contrast to them.
7. **Explore the Manga Universe** — an optional, clearly separated catalog-discovery area for titles whose metadata is known but whose reading availability has not yet been verified.

Home should not become a long, unbounded list. Each section should have a clear purpose, compact initial content, and a See All route when a larger collection is useful. Sections should be independently loadable: a failure in one section must not block the others.

### 2.1 Navigation direction

Proposed bottom navigation:

- **Home**
- **Library**
- **Updates**
- **Browse**
- **More**

History is not a primary navigation destination. The existing History screen is accessible from More and retains its current behavior. A richer personal reading timeline is explicitly deferred to a later phase. Browse and More should keep distinct responsibilities; do not duplicate existing Mihon destinations without a clear user benefit.

The five primary destinations are fixed for the current Home foundation:

- Home
- Library
- Updates
- Browse
- More

The More screen provides a direct History entry. This is a navigation relocation only: the existing History screen, data flow, and actions are preserved. The proposed expansion into a personal reading timeline is out of scope for this milestone and remains a future product idea.

## 3. Personalization and recommendation behavior

Recommendations should combine explicit user preference with carefully interpreted reading behavior.

### 3.1 Signals that may inform recommendations

**Explicit signals** may include favorites, likes/dislikes, ratings, categories, direct feedback, and user-maintained tags or notes.

**Behavioral signals** may include reading progress, completion, repeated engagement, frequency, skipped chapters, and patterns of following or returning to a title.

**Content signals** may include genres, tags, themes, synopsis, authors, artists, and other trustworthy metadata.

Popularity and trend information can help diversify discovery, but must remain distinguishable from personal relevance.

### 3.2 Do not confuse activity with preference

- Reading a title does not automatically mean the user likes it.
- Abandoning or pausing a title does not automatically mean the user dislikes it.
- A skipped chapter or short reading session is weak evidence on its own.
- Incognito activity must not contribute to personalization.
- Explicit feedback should take precedence over uncertain behavioral inference.

The recommendation system should allow the user to correct its assumptions through actions such as **Not interested**, **More like this**, **Already read**, and **Hide**. Where practical, provide **Why am I seeing this?** with a concise explanation of the strongest contributing signals.

The profile should distinguish explicit preferences from inferred preferences. Inferences must be revisable rather than treated as permanent facts.

### 3.3 Cold start and local-first ranking

On first use, Yomira may offer optional preference setup, but must not force a lengthy questionnaire before the user can read. If the user skips onboarding, Home can begin with Continue Reading, library-derived information, and modest discovery, then learn from permitted activity.

Basic ranking should work locally. A paid API, cloud AI, or remote account must not be required to produce a useful Home experience. Optional semantic enrichment may be considered later, subject to the privacy boundaries in the product context document.

## 4. Metadata discovery and actual reading availability

A catalog entry and a readable manga are not the same thing. Home must not imply that a title can be read merely because a metadata provider knows about it.

### 4.1 Separate responsibilities

The planned system has three conceptual layers:

1. **Discovery and Metadata Providers** — providers such as MangaUpdates, MyAnimeList, or other suitable catalogs may supply identity and descriptive metadata: canonical and alternative titles, cover, synopsis, genres, tags, author, artist, publication status, and popularity signals.
2. **Yomira Intelligence** — resolves identities, builds similarity signals, learns permitted preferences, and ranks candidates for Home.
3. **Installed Extensions and Reading** — installed Mihon extensions remain the route to source search, source-specific manga entries, chapter lists, and the existing reader.

Metadata providers are not content providers and must not be treated as proof that a translation, scanlation, extension, or chapter is available. Provider integrations should sit behind replaceable adapters rather than being hard-wired into recommendation logic.

### 4.2 Internal manga identity and source mapping

Yomira should have a stable internal manga identity that can represent one work across metadata providers and multiple extension results.

The identity model may include:

- A Yomira-owned internal ID.
- Canonical title and known alternative titles.
- External metadata-provider IDs.
- Descriptive metadata such as cover, synopsis, genres, tags, author, and artist.
- One or more mappings to source-specific manga entries, including the source identity and source-specific ID.
- Match confidence and the evidence used to establish a mapping.

A matching title string alone is not sufficient to silently equate two entries. When confidence is low, show candidates and ask the user to confirm the correct work. Once confirmed, persist the mapping so the user does not need to repeat the match process unnecessarily.

### 4.3 Reading availability states

Use honest, scoped availability labels. Suggested states:

- **Readable** — a matching entry was found through an installed extension, a chapter list is available, and at least one chapter/page access check has succeeded.
- **Limited** — a matching entry exists, but chapter coverage is incomplete, some chapters are missing, or access is only partially validated.
- **Unverified** — metadata exists, but no usable installed-source match has yet been validated.
- **Unavailable in installed sources** — a search was performed against the user's currently installed sources and no usable match was found.

“Unavailable in installed sources” must not be presented as “unavailable everywhere.” Availability changes over time and depends on the user's installed extensions, region/network conditions, and the source's current behavior.

The exact validation depth and expiry policy should be designed with Source Health. A title should not be labelled Readable solely because search returned a matching name.

### 4.4 Availability-aware recommendations

The primary recommendation areas — especially Picked for You and Because You Read — should prioritize titles with a verified reading path. Catalog-only titles may still be surfaced in the separate Explore the Manga Universe area, but their state must be visible before the user invests time in them.

Ranking should balance:

- Personal taste match.
- Similarity to known interests.
- Diversity and discovery value.
- Popularity/trend signals.
- Reading availability and match confidence.

Availability is an eligibility condition or a major ranking factor for the primary reading recommendations, not a cosmetic badge. Exact weights should be tested rather than hard-coded as product truth. A strong taste match with no validated reading path may belong in catalog exploration rather than displacing a readable recommendation.

### 4.5 Find a Reading Source

For a catalog title without a validated source, provide a **Find a Reading Source** action that searches the user's installed extensions in a managed way, rather than requiring the user to open each extension manually.

This action can discover and validate candidates; it cannot promise that a translator, scanlation, extension, or chapter exists. It must respect extension behavior and user consent. It should not install extensions, distribute extension APKs, bypass access controls, or silently change VPN/DNS settings.

### 4.6 Availability index and refresh

Maintain a cached availability record so Home does not repeat source searches every time it opens. A record may contain:

- Internal manga identity and source-specific candidate mappings.
- Source and operation checked.
- Match confidence and validation evidence.
- Chapter count or known coverage, where available.
- Last checked time and next revalidation/expiry time.
- Result state and failure classification.

Revalidate on demand, when a user requests a source search, or when a cached result expires according to a deliberate policy. Avoid repeatedly probing every title and every extension on every Home visit. Source Health evidence should be reused where appropriate; availability must remain distinct from a global source-health label.

## 5. Fast Home: local-first and progressive loading

Home must render from local data and must not wait for network calls before becoming usable.

### 5.1 Local Home snapshot

Persist a compact Home snapshot so a returning user can see the last known Home content immediately. It may include:

- Manga identity and display title.
- Alternative title where useful.
- Cached thumbnail reference.
- Short synopsis or metadata excerpt.
- Recommendation reason and locally available ranking signals.
- Last-known availability state and check time.
- Last-known chapter/update information.
- Snapshot generation/update time.

The snapshot is a presentation cache, not the authoritative source of truth. It must be possible to refresh or rebuild it from owned local data and provider/source observations.

### 5.2 Stale-while-revalidate

On Home entry:

1. Render the latest usable local snapshot immediately.
2. Mark stale information subtly when that helps the user understand its age.
3. Refresh eligible data in the background.
4. Update only the sections whose new data is ready.
5. Keep the existing content visible if refresh fails.

A network failure must not turn Home into a blank loading screen. A refresh indicator should not block scrolling or navigation.

### 5.3 Independent sections and progressive loading

The Home shell and locally available sections should appear first. Remote-dependent sections may update independently as results arrive. One provider timeout, extension failure, or unavailable section must not hold the entire Home screen hostage.

Use pagination for larger See All collections. Load a modest first page from local data, then request further pages as the user approaches the end. Avoid fetching an entire catalog simply because the user opened Home.

### 5.4 Image and cache strategy

- Use cached, appropriately sized thumbnails in Home cards.
- Load full-resolution covers on detail pages only when needed.
- Show stable placeholders while an image is unavailable.
- Deduplicate requests for the same image.
- Avoid repeated downloads when a valid cached image exists.
- Bound cache growth and define an eviction policy.
- Keep thumbnail decoding and cache writes from creating visible scroll or reader jank.

### 5.5 Smart prefetch

Prefetch only a small number of likely-nearby thumbnails around the visible viewport. Prefetch should be cancellable, bounded, and responsive to network quality and user activity.

Do not prefetch manga chapter pages for Home recommendations. Chapter-page prefetch belongs to the reader's own navigation behavior. On slow or unstable connections, reduce or suspend nonessential Home prefetch. On faster connections, allow modest prefetch while preserving the reader's priority.

### 5.6 Background refresh cadence

Refresh frequency should depend on data type and freshness needs rather than using one global refresh loop.

| Data | Preferred behavior |
|---|---|
| Local recommendation ranking | Recompute locally when relevant profile/library inputs change, or when the cached ranking becomes stale |
| Metadata | Cache and refresh periodically or when a detail is opened |
| Cover thumbnails | Fetch when needed; reuse cache |
| Chapter updates | Use scheduled/update mechanisms already available where practical |
| Source availability | Check on demand or when its cached validation expires |
| Trending/popularity | Refresh less frequently and independently |
| Home snapshot | Rebuild locally when its inputs change; persist for the next launch |

These are behavioral guidelines, not final intervals. Exact intervals, quotas, and expiry values require measurement and implementation review.

## 6. Reading-first resource policy

**The reader always wins.** Home intelligence must not take bandwidth, CPU, memory, or disk I/O in a way that makes active manga reading slower or less reliable.

### 6.1 Priority classes

Use the following conceptual priority order when Yomira-owned work can be coordinated:

| Priority | Work | Policy |
|---|---|---|
| **P0 — Active Reading** | Current page requests, reader-required image work, and the reader's own next-page prefetch | Highest priority; must remain responsive |
| **P1 — Direct User Action** | Manual search, opening manga details, navigation, and user-triggered source lookup | Serve promptly; do not let background work delay it |
| **P2 — Home Preparation** | Home thumbnail prefetch, nonessential metadata refresh, recommendation refresh | Defer, reduce, or cancel when it competes with P0/P1 |
| **P3 — Background Maintenance** | Catalog refresh, trending updates, bulk availability checks, and cache housekeeping | Lowest priority; defer while reading or under resource pressure |

The reader's own next-page prefetch is part of P0. Do not accidentally deprioritize it as generic background prefetch.

### 6.2 Active-reading behavior

When the reader becomes active:

- Stop scheduling new nonessential Home prefetch.
- Cancel or defer cancellable Home/background jobs that could compete with reader work.
- Let already-running low-priority work finish only when it is safe and does not create meaningful contention; otherwise cancel it.
- Avoid bulk metadata, catalog, trending, or availability refresh.
- Keep reader-required requests and next-page prefetch eligible for the highest priority.
- Bound memory use and image decoding so Home cannot crowd out reader pages.

When the user leaves the reader, resume eligible work gradually rather than releasing every queued task at once. Respect network quality, battery/resource conditions, and current user interaction.

### 6.3 A coordinated resource governor, not a parallel scheduler island

The implementation should investigate a **Priority-Aware Network Scheduler / Resource Governor** that coordinates Yomira-owned background work with the actual Mihon request and image-loading pathways.

It is not enough to create a Yomira-only queue if Mihon reader and extension requests continue through unrelated clients and compete with it. Before implementation, inspect:

- HTTP clients and OkHttp dispatcher configuration.
- How extensions issue source/search/chapter/page/image requests.
- Reader page loading and next-page prefetch.
- Image loader, decoding, and cache pipelines.
- Download and update managers.
- Coroutine dispatchers and WorkManager jobs.
- Cancellation and lifecycle boundaries.

The correct integration point must be chosen from the actual code. OkHttp dispatcher limits are concurrency controls, not a complete semantic priority system by themselves. Coroutine scheduling also does not automatically prioritize network requests. WorkManager is suitable for deferrable work, not a substitute for immediate arbitration of active reader requests.

Where the code permits, use app-owned queues, bounded concurrency, cancellation tokens, and explicit active-reading state. If extension requests use pathways that cannot safely be coordinated without invasive Mihon changes, document that limitation and protect the reader by first restricting Yomira-owned work. Do not claim a universal priority guarantee until the request paths have been audited and tested.

### 6.4 What this policy can and cannot guarantee

Yomira can prevent its own optional work from needlessly competing with reading, limit its own concurrency, and cancel/defer work it controls. It cannot guarantee reserved bandwidth against a slow network, a remote server, Android scheduling, or extension behavior outside the integration boundary.

The acceptance target is practical isolation: Yomira's own Home and maintenance tasks should not materially degrade reader responsiveness under tested conditions.

## 7. Proposed high-level architecture

The following is a conceptual responsibility map, not a final package/class design:

- **Home UI:** renders local state and exposes user actions; does not issue ad hoc network requests from individual cards.
- **Home Repository:** composes local snapshot, recommendation results, update summaries, metadata, and availability.
- **Local database:** stores Yomira-owned recommendation/profile data, metadata cache, availability records, and Home snapshot. Existing Mihon data should be reused through narrow boundaries rather than duplicated without reason.
- **Recommendation Engine:** performs local candidate filtering, ranking, diversity, and explanation-reason generation.
- **Metadata Provider adapters:** isolate provider-specific APIs, identifiers, mapping, and refresh rules.
- **Source/Extension integration:** searches installed extensions and validates source-specific manga candidates through existing Mihon pathways where possible.
- **Sync Coordinator:** schedules background refresh and coordinates refresh eligibility.
- **Image cache/loader:** manages thumbnails, deduplication, bounded storage, and cancellable prefetch.
- **Priority-Aware Resource Governor:** coordinates Yomira-owned network/CPU/memory/disk work with reader activity, subject to the integration limits described above.

UI components should observe repository/local state. They should not independently fetch metadata, availability, or images in a way that creates uncoordinated network traffic.

## 8. UX states and failure behavior

Home should define clear states for:

- First launch with no snapshot.
- Returning launch with fresh snapshot.
- Returning launch with stale snapshot.
- Offline mode.
- Slow or unstable network.
- One metadata provider unavailable.
- Installed extension search failure.
- Title found but chapter list unavailable.
- Partial chapter coverage.
- No match in currently installed extensions.
- Empty Library / cold-start personalization.
- Background refresh cancelled because the reader became active.

Each state should preserve access to the Library and reader. Errors should be scoped to the affected section or action; do not replace the whole Home screen with a generic error. Distinguish “no new chapters” from “update check failed,” and “no source found in installed extensions” from “the title does not exist.”

## 9. Performance and acceptance criteria

Treat these as targets to validate, not claims about current performance:

1. A returning Home launch renders usable local content without waiting for an API or extension search.
2. A cold launch with no snapshot shows a useful local shell and does not wait for every remote section.
3. Home remains navigable and scrollable on slow Wi-Fi and offline.
4. A failed metadata provider or extension does not block unrelated Home sections.
5. A refresh never requires clearing the existing Home content first.
6. Thumbnails are cached, deduplicated, bounded, and loaded at appropriate sizes.
7. See All uses incremental loading rather than an unbounded initial fetch.
8. Home does not prefetch chapter pages.
9. Entering the reader pauses or reduces nonessential Home/background work.
10. Reader page loading and reader-owned next-page prefetch remain responsive during Home refresh/prefetch tests.
11. Leaving the reader resumes eligible background work gradually.
12. Availability labels reflect evidence and scope; no metadata-only entry is presented as verified readable.
13. Recommendation feedback changes future ranking in a predictable, explainable way.
14. Incognito activity does not influence personalization.
15. Offline reading and core Mihon reader behavior remain independent of Home intelligence, metadata providers, and AI.

Performance testing should compare reader behavior with Home/background work idle versus active, under both good and constrained network conditions. Measure actual request latency, page display time, scrolling jank, memory pressure, and cancellation behavior rather than relying only on subjective impressions.

## 10. Suggested implementation sequence

Sequence is intentionally dependency-aware. It is not a commitment to implement every feature in one release.

### Phase A — Audit and product shell
- Map current Mihon navigation and reader behavior.
- Identify the safest Home entry point and existing reusable UI patterns.
- Define Home section states and local data ownership.
- Audit reader/extension HTTP and image-loading pathways before proposing a scheduler.
- Preserve a working route to Library and reading at every step.

### Phase B — Local Home foundation
- Build the Home shell and local snapshot flow.
- Surface Continue Reading and local library-derived sections first.
- Add stale-while-revalidate and independent section loading.
- Add thumbnail cache policy and bounded, cancellable prefetch.
- Validate offline and slow-network behavior.

### Phase C — Recommendation foundation
- Define Yomira-owned preference/profile data boundaries.
- Implement explicit feedback and safe behavioral signals.
- Add local ranking, diversity, and explanation reasons.
- Exclude incognito signals and distinguish inference from explicit preference.

### Phase D — Metadata identity and availability
- Add provider adapters and stable internal manga identity.
- Implement source-result matching and user confirmation for ambiguous matches.
- Define availability records, evidence, and expiry with Source Health.
- Prioritize verified-readable candidates in primary recommendation sections.
- Add Find a Reading Source with honest outcomes.

### Phase E — Resource coordination and polish
- Implement only the resource-governor integration justified by the Mihon audit.
- Test active-reader protection across network, CPU, memory, and disk activity.
- Add remaining discovery sections, update summaries, pagination, and empty/error states.
- Tune refresh intervals and ranking weights from measured behavior.

## 11. Open decisions requiring future review

Do not silently convert these into fixed architecture decisions:

- Final visual order and density of Home sections.
- Whether History belongs in bottom navigation, More, or a Home subsection.
- Exact recommendation ranking weights and diversity rules.
- Which metadata providers are worth supporting and their terms/API constraints.
- Exact internal manga identity schema and match-confidence thresholds.
- Availability validation depth, cache expiry, and revalidation quotas.
- Exact Home snapshot schema and cache eviction policy.
- Thumbnail dimensions, prefetch window, and concurrency limits.
- How much of Mihon's extension request lifecycle can be coordinated without destabilizing the reader.
- Whether a unified scheduler can cover extension traffic or whether the first implementation must only govern Yomira-owned traffic.
- Performance budgets and device/network test matrix.

## 12. Non-negotiable product principles

1. **Reading first:** intelligence must never become more important than opening and reading manga.
2. **Local-first Home:** render from local state; network refresh is incremental and nonblocking.
3. **Readable discovery:** primary recommendations should have a verified path to reading.
4. **No false promises:** metadata existence is not reading availability.
5. **User agency:** uncertain identity matches and source migrations require user confirmation.
6. **Privacy by default:** no incognito signals; no mandatory cloud AI.
7. **Resource restraint:** bounded, cancellable background work across network, CPU, memory, and disk.
8. **Preserve Mihon:** extend existing reader/source behavior carefully; audit before invasive changes.
9. **Evidence before implementation claims:** planning language must not be mistaken for shipped functionality.
