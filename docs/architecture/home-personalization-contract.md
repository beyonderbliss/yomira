# Home Personalization Foundation

**Status:** Audit completed; design contract v0.1 (proposed, not implemented)
**Baseline:** `main` at `4358879ab8176b4ed45c610aabf7aebd0dcd1804`
**Working branch:** `feature/home-personalization-foundation`
**Decision authority:** Nyx
**Scope:** Existing local data, incognito boundary, signal semantics, and the minimum contract needed before implementing personalized Home recommendations.

> This document distinguishes verified repository behavior from proposed Yomira behavior. It does not claim that a recommendation profile, global manga identity, feedback controls, or ranking engine already exists.

## 1. Executive decision

Yomira has enough local reading and library data to begin a conservative personalization foundation, but it does not yet have a trustworthy cross-source work identity or a dedicated explicit-feedback model.

The first personalization implementation must therefore be **local, read-only, explainable, and conservative**:

- Reuse Mihon's existing local state through narrow read-only queries.
- Keep explicit user curation separate from behavioral observations.
- Never interpret reading activity alone as a like/dislike.
- Exclude incognito reading at the point where reading state is recorded; do not attempt to infer or reconstruct it later.
- Do not merge source-specific manga entries into one work without a separately verified identity mapping.
- Keep the existing Home sections and reader functional when personalization has no data or fails.

No recommendation engine, metadata provider, profile table, ranking weights, or Home UI is implemented by this design document.

## 2. Repository audit — verified findings

### 2.1 Local manga and library state

Source: `data/src/main/sqldelight/tachiyomi/data/manga.sq`

The existing `manga` table contains:

- Source-specific identity: `id`, `source_id`, and `remote_url`.
- Source-provided descriptive fields: title, alternative titles, author, artist, description, genres, status, cover, language, content rating, rating, and other source metadata.
- User-maintained fields: `user_favorite_at`, `user_notes`, reader flags, and chapter flags.
- A uniqueness constraint on `(source_id, remote_url)`.

**Interpretation:** a local manga row identifies an entry from one source. It is not a globally canonical manga/work identity. Similar titles from different extensions must remain separate until a trusted mapping exists.

The existing `getFavorites` query returns rows where `user_favorite_at IS NOT NULL`. The `libraryView` also aggregates chapter totals, read count, latest upload, latest fetch, bookmark count, last-read timestamp, and category IDs for library manga.

### 2.2 Categories

Sources:
- `data/src/main/sqldelight/tachiyomi/data/category.sq`
- `data/src/main/sqldelight/tachiyomi/data/manga_category.sq`
- `domain/src/main/java/tachiyomi/domain/category/model/Category.kt`

Categories are user-created labels with name, order, and flags; manga-to-category membership is stored locally.

**Interpretation:** category membership is organizational intent, not inherently a genre preference or positive/negative rating. Do not infer that a category named "Later", "Dropped", "Archive", or any arbitrary user label expresses dislike. Any semantic use of category names requires explicit user configuration or a carefully designed opt-in mapping.

### 2.3 Reading progress, bookmarks, and history

Sources:
- `data/src/main/sqldelight/tachiyomi/data/chapter.sq`
- `data/src/main/sqldelight/tachiyomi/data/history.sq`
- `data/src/main/sqldelight/tachiyomi/view/historyView.sq`
- `data/src/main/sqldelight/tachiyomi/view/libraryView.sq`
- `domain/src/main/java/tachiyomi/domain/history/model/HistoryWithRelations.kt`

Available local signals include:

- Chapter read state: `user_read`.
- Last page reached: `user_last_page_read`.
- Chapter bookmark: `user_bookmark`.
- Reading history timestamp: `history.read_at`.
- Accumulated session reading duration: `history.read_duration`.
- Library aggregate read count and latest reading timestamp.

The current `recentlyRead` query selects the latest history row per manga and orders by read time. History rows are created/updated by the existing reader history path.

**Interpretation:**
- Progress and completion establish engagement, not enjoyment.
- A bookmark indicates a wish to preserve or revisit a chapter; it does not establish a manga-level like.
- Reading duration is contextual and should not be treated as a direct quality or preference score.
- A title being opened, read, completed, paused, or abandoned is not by itself a reliable positive or negative preference.

### 2.4 Incognito behavior

Sources:
- `app/src/main/java/eu/kanade/domain/source/interactor/GetIncognitoState.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt`
- `domain/src/main/java/tachiyomi/domain/history/interactor/UpsertHistory.kt`
- `data/src/main/java/tachiyomi/data/history/HistoryRepositoryImpl.kt`

The reader resolves incognito state for the manga's source when loading the chapter. The state combines global incognito mode with source/extension-specific incognito configuration.

The current ReaderViewModel:
- Returns before saving chapter page progress when incognito is active.
- Returns before writing reading history when incognito is active.
- Returns before automatically updating external tracker chapter progress when incognito is active.

The history repository itself is a generic persistence layer and does not independently know about incognito. The reader guards its calls before they reach that repository.

**Verified boundary:** the normal reader path suppresses the above writes while its resolved incognito state is active. This audit does not claim that every possible manual/library action or every future data-ingestion path is automatically covered. Any new personalization event source must carry an explicit privacy decision and must not bypass the reader's incognito boundary.

**Important lifecycle finding:** `ReaderViewModel.init()` calls `getIncognitoState.await(manga.source)` once and stores the result in a plain `incognitoMode` Boolean. `GetIncognitoState` also exposes a reactive `subscribe(sourceId)` flow that combines global incognito preference, per-extension incognito preferences, and extension-package state, but the inspected ReaderViewModel does not collect that flow. `ReaderActivity` separately observes the global incognito preference and finishes when it changes to disabled; it does not finish when global incognito is enabled mid-session, and it does not observe the source-specific incognito set. Therefore, a change from non-incognito to incognito while the ReaderViewModel remains alive can leave its cached Boolean false. The source inspection confirms this limitation; the exact in-app path and practical reachability of changing these preferences while a reader is active have not yet been established.

**Privacy invariant:** a future fix should make the Reader's privacy decision reactive or otherwise guarantee that changes take effect before any subsequent progress/history/tracker write. When incognito becomes active, pending delayed progress writes must also be reviewed; merely changing the Boolean is insufficient if a previously scheduled write can still execute. Do not add a second event collector that records page views, sessions, or chapter activity independently of the existing reader privacy guard. Do not reconstruct incognito activity from network/source logs.

### 2.5 Tracker data and score provenance

Sources:
- `data/src/main/sqldelight/tachiyomi/data/manga_track.sq`
- `domain/src/main/java/tachiyomi/domain/track/model/Track.kt`
- `app/src/main/java/eu/kanade/tachiyomi/data/track/BaseTracker.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/manga/track/TrackInfoDialog.kt`

The existing tracker record stores a numeric `score` per manga/tracker, alongside remote list status and chapter progress. The tracking UI allows the user to select a score and calls `Tracker.setRemoteScore`, which writes the selected value to the remote service and upserts the returned track locally. However, tracker binding and refresh paths also copy personal fields—including score—from the remote tracker record into the local track. The persisted score has no provenance field distinguishing a score deliberately entered in Yomira from one synchronized from the external account.

**Interpretation:** tracker score is mixed-origin data. It may reflect a user rating on an external service, but Yomira cannot reliably establish its origin or freshness from the local schema alone. It must not be treated as a verified explicit preference signal in the first personalization version. Tracker status and chapter progress are likewise external list state, not a reliable substitute for Yomira's own preference feedback.

A future integration may reconsider tracker scores only if it introduces clear provenance/consent semantics and handles remote synchronization, deletion, and conflicting updates explicitly.

### 2.6 Current Home behavior

Source: `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeTab.kt`

The current Home foundation reads:
- Continue Reading through existing next-chapter/manga interactors.
- Recently Read through `GetHistory.subscribeRecentlyRead()`.
- New in your library through the existing local Updates repository/interactor path.

These are display/read paths. They do not constitute a user preference profile or recommendation engine. Existing sections must remain independently usable and must not wait for a personalization result.

### 2.7 Metadata and identity readiness

The manga row stores source-provided descriptive metadata, including genres, authors, artists, alternative titles, and descriptions. The repository currently has no dedicated Yomira-owned canonical work identity or cross-source source-mapping table in the inspected schema.

The Home plan proposes a future identity layer containing a Yomira internal ID, canonical/alternative titles, external metadata IDs, source-specific mappings, and match confidence/evidence. That remains a plan, not an implemented contract.

The `manga_track` table stores tracker-specific IDs and tracking state. Its existence alone does not prove that every tracker mapping is a verified canonical identity or that two source rows represent the same work.

**Consequence:** do not deduplicate, aggregate taste, or rank cross-source entries as one work until identity resolution is designed and verified. For an initial local-only prototype, any profile evidence must remain attached to its source-specific manga row.

## 3. Signal classification for the first profile

| Existing signal | Meaning supported by code | Personalization treatment |
|---|---|---|
| Favorite / library membership | User deliberately keeps the source entry in the library | Explicit curation; a positive-interest hint, not an unconditional like |
| Category membership | User organizes a manga under a custom category | Neutral by default; no inferred sentiment from category name |
| User notes | User-maintained free text | Do not parse automatically in v0.1 |
| Chapter bookmark | User marks a chapter for later reference/revisit | Weak revisit intent; not a manga-level like |
| Last page / read progress | Reader progress on a chapter | Engagement only; never positive or negative sentiment by itself |
| Chapter read state | Chapter marked read | Completion/activity only; not proof of enjoyment |
| Reading history timestamp | Reader recorded a read event | Recency/engagement only |
| Reading duration | Accumulated reading session duration | Context only; no direct preference weight in v0.1 |
| Source-provided genre/author/artist/description | Metadata supplied by a source | Content descriptors, with source provenance and quality caveats |
| Explicit feedback controls | No dedicated Yomira local feedback model was found in the inspected schema | Future high-confidence signal; not available yet |

A future profile may use a three-way evidence vocabulary:
- **Explicit preference:** a direct user action whose meaning is unambiguous (for example, a future "More like this" or "Not interested" control).
- **Curated interest:** deliberate organization such as adding a title to the library; meaningful but not identical to a rating.
- **Behavioral observation:** reading progress, completion, recency, and bookmarks; weak, contextual, and non-sentiment-bearing unless later validated.

Do not collapse these classes into one opaque numeric score.

## 4. Proposed v0.1 personalization contract

### 4.1 Ownership and storage

- Mihon remains the owner of library, category, chapter, bookmark, and reading-history state.
- Personalization reads those records; it does not rewrite them.
- If derived profile state is later persisted, it belongs in a Yomira-owned data layer with a rebuild/clear path. Do not add a schema or persistent profile table until the signal semantics and data lifecycle are reviewed.
- Raw manga content, page images, credentials, cookies, and unrestricted source URLs are not profile inputs.

### 4.2 Identity boundary

- The profile input key is initially the existing local manga row ID, understood as a source-specific entry.
- No title-string-only merge is allowed.
- A future cross-source work ID requires an explicit mapping record with provenance, confidence, and a user-confirmation path for ambiguous matches.
- External tracker IDs may be candidate evidence, not automatic proof of identity.

### 4.3 Ranking boundary

For the first implementation:
- Prefer deterministic, local rules over AI.
- Do not assign a positive or negative sentiment weight to progress, completion, pause, abandonment, reading duration, or bookmark state.
- Favorites may be used as curated-interest context, but must remain distinguishable from explicit ratings/likes.
- Categories remain neutral until the user explicitly maps a category to a preference meaning.
- Explicit feedback, once implemented, must override weaker inferred signals.
- Every recommendation must be able to expose its strongest reason(s); do not return an unexplained score alone.
- Popularity/trending, if added later, must remain a separate discovery signal from personal relevance.

No numeric weights or final ranking formula are approved by this document.

### 4.4 Privacy and lifecycle

- Incognito activity is excluded at ingestion; no later aggregation or repair job may reintroduce it.
- Profile derivation must be local by default and must not require an account, cloud service, paid API, or AI model.
- Provide a future way to rebuild and clear derived profile data without deleting the user's Mihon library/history.
- If profile computation fails or has no evidence, Home falls back to its existing local sections.
- A user must be able to correct or dismiss a recommendation; the future feedback model must preserve the difference between "not interested", "already read", and "hide".

### 4.5 Performance and independence

- No network request is introduced by profile computation.
- No recommendation computation may block Reader startup, page loading, chapter progress saving, or the current Continue Reading path.
- Begin with bounded local queries and small candidate sets; measure before adding persistent snapshots or background jobs.
- Home's Continue Reading, Recently Read, and New in your library remain available when personalization is disabled, empty, stale, or unavailable.

## 5. Explicitly out of scope

This audit/design slice does not implement:
- A recommendation engine or ranking weights.
- A new Yomira profile database/table.
- Global Manga Identity or automatic cross-source matching.
- External metadata provider integration or remote catalog search.
- AI-generated taste inference.
- Trending, Hidden Gems, or Explore the Manga Universe data.
- Home-owned prefetch, network scheduling, VPN behavior, or Source Health runtime coupling.
- Changes to Mihon's reader, history, library, bookmark, or update write paths.

## 6. Remaining verification before implementation

1. **Incognito active-session exposure — partially verified.** The global switch exists on More and the source/extension-specific switch exists on Extension Details. Both write preferences observed by `GetIncognitoState.subscribe`. However, the inspected navigation/lifecycle does not establish a normal single-window path for changing either setting while the separate ReaderActivity remains alive. Multi-window or other lifecycle overlap has not been tested. Do not describe this as a reproduced privacy leak.
2. **Persistence-boundary behavior — still requires a design decision.** A delayed page-progress save is moved to an application-scoped coroutine and can outlive the ReaderViewModel's delay job. A future fix must re-check the effective privacy state immediately before persistence and before completion side effects such as tracker progress updates. A reactive UI-state update alone is not sufficient. The exact concurrency guarantee when a preference changes at the same instant as a database write remains to be specified.
3. **Focused privacy tests — absent in the inspected test tree.** The recursive repository tree contains no ReaderViewModel or incognito-specific test file. This is a bounded tree audit, not a claim that no indirect coverage exists. Any code fix should add focused tests for global and extension-specific transitions, delayed pending progress, app-scoped writes, history, and tracker side effects.
4. **Tracker score provenance — completed.** The UI can set scores, but tracker binding/refresh also synchronizes remote scores and the local schema stores no origin. Tracker score remains excluded from v0.1.
5. **Explicit feedback — product/model work remains.** No dedicated Yomira-local explicit preference model was found in the inspected schema. Define the meaning and lifecycle of controls such as “More like this”, “Not interested”, and “Hide” before adding storage.
6. **Manga Identity — architecture work remains.** The Home plan proposes an identity layer, but no canonical cross-source mapping is implemented. Define source mapping, provenance, confidence, and ambiguous-match confirmation before cross-source recommendations.

No reader code change is authorized by this audit alone. The immediate safe output is to preserve the verified UI/control paths and the still-unverified active-session exposure as separate facts.

## 7. Source references

- `data/src/main/sqldelight/tachiyomi/data/manga.sq`
- `data/src/main/sqldelight/tachiyomi/data/chapter.sq`
- `data/src/main/sqldelight/tachiyomi/data/history.sq`
- `data/src/main/sqldelight/tachiyomi/data/category.sq`
- `data/src/main/sqldelight/tachiyomi/data/manga_category.sq`
- `data/src/main/sqldelight/tachiyomi/data/manga_track.sq`
- `data/src/main/sqldelight/tachiyomi/view/libraryView.sq`
- `data/src/main/sqldelight/tachiyomi/view/historyView.sq`
- `data/src/main/sqldelight/tachiyomi/view/updatesView.sq`
- `app/src/main/java/eu/kanade/domain/source/interactor/GetIncognitoState.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/reader/ReaderViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeTab.kt`
- `docs/product/yomira-home-experience-plan.md`
- `docs/product/yomira-product-context-and-roadmap.md`


## 8. Incognito control-path audit — 2026-12-26

The control paths are now identified in source:

- **Global control:** `app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt` exposes the Incognito switch. `MainActivity` wires the preference and resets global incognito to disabled on app relaunch. When global incognito is disabled, MainActivity pops source-related routes; ReaderActivity also finishes.
- **Extension-specific control:** `app/src/main/java/eu/kanade/presentation/browse/ExtensionDetailsScreen.kt` exposes an Incognito switch for an installed extension. `ExtensionDetailsViewModel.toggleIncognito` calls `ToggleIncognito.await`, which updates `SourcePreferences.incognitoExtensions`.
- **Reactive source:** `GetIncognitoState.subscribe(sourceId)` combines the global preference, extension-specific package set, and extension-package state. The Extension Details screen itself observes the extension-specific preference and reflects the switch state.

**Exposure qualification:** these controls are hosted by the main app navigation, while the reader is a separate `ReaderActivity`. The ordinary single-window navigation path that would let a user change these controls while the same ReaderViewModel remains alive was not established in this inspection. Android multi-window, process/lifecycle edge cases, and external activity transitions were not exercised. The correct finding remains: stale cached state is verified in implementation; a user-reachable active-reader transition is not yet verified.

**Write-path finding:** page progress can be delayed in `viewModelScope`, then handed to `appScope` for persistence under a mutex. `saveHistory()` also launches app-scoped work and calls `saveChapterProgress()`. Because these operations can outlive the reader UI coroutine, cancelling the delay job or updating only the cached Boolean is not a sufficient privacy boundary. A future fix must define and test the check at the actual persistence/side-effect boundary.

**Test inventory:** the recursive tree at baseline `f8633ea65a35dbe66a134c20c594d508bddc275c` contains no ReaderViewModel/incognito-specific test file. Existing tests cover unrelated backup, download, migration, utility, and domain behavior. This does not rule out indirect coverage; it establishes that focused privacy coverage was not found.

No application code was changed. The next implementation decision is whether Yomira intends mid-session Incognito activation to take effect immediately even in multi-window/lifecycle overlap. Until that behavior is specified, a speculative ReaderActivity/ReaderViewModel change could introduce regressions without closing a proven user path.


## 9. Proposed explicit-feedback semantics — v0.1

The Home plan names four user corrections. They must remain semantically distinct rather than being collapsed into one rating:

| Action | Meaning | Personalization effect | Must not mean |
|---|---|---|---|
| **More like this** | The user explicitly wants more works resembling this item | Positive explicit evidence for this work and, only when reliable metadata/identity exists, its verified content attributes | A blanket endorsement of every title from the same source or creator |
| **Not interested** | The user does not want this specific work recommended | Negative explicit evidence for this work; do not generalize to genres/tags without a separate user action | Proof that the user dislikes its genre, author, or all similar works |
| **Already read** | The user says this work is already read, regardless of whether local chapter state is complete | Recommendation eligibility/status correction; exclude or deprioritize as already read according to the surface | A like, dislike, or quality rating |
| **Hide** | The user does not want this work shown in Home recommendation surfaces | Reversible presentation suppression for the work | A negative taste signal or deletion from Library/history |

Additional rules:

- Feedback is explicit user input and must be stored separately from inferred behavioral observations.
- Each action must be reversible or clearable. A later explicit correction replaces the active state for the same action/scope; the system must not accumulate contradictory active states.
- Feedback attaches to the exact source-specific manga entry or a separately verified internal work identity. It must not silently propagate across source entries without a confirmed identity mapping.
- Already read is not inferred from a single local chapter flag when source coverage may be incomplete; distinguish the user's explicit assertion from local progress.
- Hide affects recommendation presentation only. It must not remove a library item, delete reading history, or block direct search/open actions.
- No numeric weight or cross-attribute propagation rule is approved here. The ranking contract must explain the active feedback reason in plain language.
- Incognito exclusion applies to feedback capture as well as passive reading observations in v0.1. Do not persist recommendation-feedback events while the effective global or source-specific Incognito state is active.
- The eventual storage model must support source/scope, action, timestamp, reversible active state, and a clear/rebuild path. This section does not approve a schema or migration.

## 10. Proposed Manga Identity mapping contract — v0.1

The Home plan's internal identity layer is a prerequisite for cross-source recommendations, not a prerequisite for a source-local personalization prototype.

### 10.1 Identity layers

Keep these concepts separate:

1. **Source entry:** one extension's manga row, currently identified locally by manga.id and the source-specific (source_id, remote_url) uniqueness pair.
2. **Yomira work identity:** a future Yomira-owned ID representing a work across source entries.
3. **External metadata identity:** an ID assigned by a metadata provider. It is evidence or a provider mapping, not automatically proof that all source entries match.

### 10.2 Mapping requirements

A future mapping record should be able to preserve:

- The Yomira work ID and the exact source-entry reference.
- Provider namespace and external provider ID, where present.
- Match method/evidence, provenance, confidence, and when the match was established.
- Mapping state, at minimum distinguishing proposed, confirmed, rejected, and superseded mappings.
- User confirmation for ambiguous matches and a correction/unlink path when a mapping is wrong.

Only confirmed mappings may be used to aggregate taste, transfer explicit feedback, deduplicate recommendations, or claim that two extension results represent the same work. A deterministic provider ID may support a high-confidence proposal, but it must not erase conflicting evidence or bypass the correction path.

### 10.3 Matching and lifecycle rules

- Title-string equality, transliteration similarity, shared author text, or a matching cover alone is insufficient for silent cross-source merging.
- Keep source-entry identity intact even after it is mapped to a Yomira work. A work mapping must not replace source-specific URLs, chapters, or extension ownership.
- If one source entry is found to map to conflicting works, stop aggregation and surface the conflict for resolution; do not choose whichever match was most recently fetched.
- Removing an extension or source entry must not silently erase the work identity or user feedback. Define orphaned mapping behavior before implementation.
- Support split/unlink correction so a false merge can be reversed without deleting the user's Mihon library or history.
- Availability remains attached to a source entry and operation evidence. A canonical work identity does not imply that every mapped source is currently readable.
- No confidence threshold, automatic merge policy, provider list, or schema is approved by this document.

### 10.4 Safe implementation sequence

1. Keep v0.1 profile evidence attached to the existing source-specific manga row.
2. Define explicit feedback semantics and local lifecycle before adding feedback storage.
3. Select metadata providers only after reviewing availability, terms, and maintenance cost.
4. Design the mapping schema and correction UX with representative ambiguous/duplicate cases.
5. Add cross-source aggregation only after confirmed mapping behavior has focused tests.

This keeps the initial personalization work useful without pretending Yomira already knows which entries across extensions are the same work.


## 11. Local Preference Profile v0.1 — proposed design

### 11.1 What the profile is

The profile is a **derived, local snapshot of evidence**, not a personality model and not a single taste score. It exists to answer a narrow product question: which content attributes has the user explicitly selected or repeatedly curated, and what evidence supports that explanation?

The profile must preserve the distinction between:

- **Explicit feedback:** direct Yomira actions with the semantics defined in §9.
- **Curated interest:** library membership/favorites, which show deliberate keeping but are not a rating.
- **Content descriptors:** source-provided genres, authors, artists, themes, and other metadata attached to the exact source entry.
- **Behavioral observations:** progress, completion, history, bookmarks, and duration. These remain excluded from v0.1 profile derivation until the Incognito lifecycle and persistence boundary have focused tests. Their existence in Mihon's database is not sufficient proof that every stored row is safe to interpret as personalization input.

A profile field must always be traceable to its source evidence. If the evidence is absent, stale, ambiguous, or unavailable, the profile must say so rather than inventing a preference.

### 11.2 v0.1 profile shape (conceptual; not a database schema)

A computed profile may expose:

- explicitPreferences: source-entry-scoped positive/negative feedback and its current state.
- curatedEntries: exact source entries currently in the user's library/favorites.
- interestDescriptors: metadata descriptors observed on curated entries, retained with source-entry provenance and counts; these are hints, not claims that the user likes every descriptor.
- excludedEntries: entries marked Not interested or Hide, with the distinct reason preserved.
- alreadyReadEntries: entries the user explicitly marked Already read.
- explanations: evidence references that can be rendered as human-readable reasons.
- coverage: whether the profile is empty, partial, or usable, and which evidence classes are unavailable.

This shape is a domain-level projection. Do not persist a duplicated aggregate profile in v0.1. Compute it from the source-of-truth local rows plus the dedicated feedback store when that store is implemented. If later profiling becomes expensive, introduce a rebuildable cache only after measuring the cost and defining invalidation.

### 11.3 Source-of-truth ownership

- Mihon remains owner of manga rows, favorites, categories, notes, chapter progress, bookmarks, and history.
- Yomira owns explicit Home feedback and any future derived profile/cache.
- The profile reads Mihon state; it does not rewrite favorites, categories, notes, chapter state, history, or tracker records.
- Clearing/rebuilding a derived profile must not clear Mihon data or explicit feedback.
- Clearing explicit feedback is a separate user action with clear scope and confirmation.
- Removing a source entry may cascade or orphan feedback only according to an explicitly designed lifecycle rule; do not let a foreign-key cascade silently erase a user's explicit preference without deciding that behavior.

### 11.4 Input policy for v0.1

| Input | Profile use | Reason |
|---|---|---|
| More like this | Include as explicit positive evidence for that exact source entry | User intent is direct |
| Not interested | Exclude that entry from recommendation candidates; retain negative reason | User intent is direct, but is not a broad genre dislike |
| Already read | Mark that entry as already read for recommendation eligibility | Status correction, not taste |
| Hide | Suppress that entry from Home recommendation surfaces | Presentation preference, not negative taste |
| Favorite/library membership | Include as curated-interest context | Deliberate curation, but not an unconditional like |
| Source-provided genre/author/artist | Preserve as descriptors attached to curated source entries | Metadata is source-specific and may be incomplete |
| Category names and membership | Exclude from sentiment inference | Arbitrary user labels have no universal meaning |
| User notes | Exclude from automatic parsing | Free text may be private, ambiguous, or unrelated to taste |
| Bookmark, page progress, read state, history, duration | Exclude from v0.1 profile derivation | Incognito lifecycle and delayed persistence boundary are not yet verified by focused tests |
| Tracker score/status/progress | Exclude | Mixed provenance and external-account semantics |
| Cross-source metadata match | Exclude unless separately confirmed | No canonical identity/mapping exists yet |

The exclusion of behavioral observations is deliberately conservative and may be revisited only after the Incognito correction is implemented, tested, and the product explicitly approves which behaviors are useful. This does not remove those signals from Mihon's existing reader or Home sections.

### 11.5 Explainability without opaque scoring

Do not approve a numeric preference score or weights in v0.1. The first explanation model is evidence-based:

- “Because you saved this title to your library” — curated-interest reason.
- “Because you selected More like this for this title” — explicit positive reason.
- “Hidden by you” — suppression state, not a taste explanation.
- “Marked Already read by you” — eligibility/status reason.
- “Not recommended because you marked this title Not interested” — explicit negative reason.

A descriptor-based reason may be shown only when the candidate and the evidence share a trustworthy, source-attributed descriptor. Phrase it as a match, not a certainty about the user's identity or personality; for example, “Shares the action genre found in several titles in your library,” not “You love action manga.”

Every reason should expose the evidence class and source entry behind it. If a title has no explainable match, do not manufacture one merely to fill a recommendation card.

### 11.6 Candidate eligibility and ordering

Apply explicit user corrections as hard, explainable eligibility rules before any future ranking:

1. Hide suppresses the entry from Home recommendation surfaces.
2. Not interested excludes the exact entry from recommendation candidates.
3. Already read marks the entry as already read and excludes it from an unread-discovery queue; another surface may still show it if it has a different explicit purpose.
4. More like this adds a positive explicit reason but does not override Hide or Not interested unless the user changes those states.
5. Existing library entries should not be presented as undiscovered recommendations; they may still appear in existing library/reading-context sections.

After these rules, v0.1 may group candidates by explainable evidence (explicit match, curated metadata match, or no personal evidence). Do not claim a quality ordering or a calibrated relevance ranking until a separate ranking contract defines tie-breaking, diversity, freshness, and validation.

### 11.7 Empty, partial, and unavailable states

- **Empty:** no explicit feedback and no usable curated entries. Continue Reading and existing Home sections remain unchanged; no forced onboarding.
- **Partial:** curated entries exist but source metadata is missing or inconsistent. Show only evidence-backed explanations; do not block Home.
- **Usable:** at least one valid evidence path exists for a candidate. Show the reason and preserve the ability to correct it.
- **Unavailable:** profile computation or feedback storage fails. Fail open for reading and fail closed for personalization writes: keep existing Home and Reader usable, but do not silently lose or pretend to save a feedback action. Surface a retryable, understandable result.

### 11.8 Privacy, retention, and user control

- All v0.1 profile computation and feedback storage remain on-device.
- No remote account, telemetry, AI provider, metadata lookup, source probe, or network request is required.
- Never store raw page content, images, credentials, cookies, unrestricted source URLs, or user notes in the profile.
- Feedback is not captured during global or source-specific Incognito.
- Do not infer or backfill preference from activity that occurred during an Incognito session.
- Provide a future way to inspect and clear explicit feedback separately from Mihon's library/history.
- Derived profile data must be rebuildable and disposable without deleting source data.
- Define backup/export behavior for explicit feedback before shipping its persistent store; do not silently include private preference data in an existing Mihon backup format.

### 11.9 Performance and dependency boundaries

- Profile derivation must use bounded local queries and run off the main thread.
- Read only the fields needed for profile evidence; do not load chapter/page content or images to infer preference.
- Do not scan all chapters/history on every Home render.
- Cache only if measurement demonstrates a need; any cache must be rebuildable and invalidated by relevant library/feedback changes.
- Reader launch, page loading, downloads, and existing Home sections must not wait for profile derivation.
- No Home-owned prefetch, remote metadata provider, Source Health evaluator call, VPN action, or extension request is part of this contract.

### 11.10 Implementation gates

The following must be completed before implementation of persistent feedback/profile code:

1. Approve the conceptual profile shape and the conservative input policy in this section.
2. Define the exact persistent feedback lifecycle, including mutually exclusive positive/negative preference, independent Already read/Hide states, undo, source-entry deletion, and backup/export.
3. Resolve and test the Incognito persistence boundary before enabling any behavioral profile input. Explicit feedback must also check current Incognito state at the action boundary.
4. Add domain tests for feedback state transitions, candidate eligibility, explanation provenance, and profile rebuild/clear behavior.
5. Define a minimal repository API and SQLDelight migration only after the lifecycle is stable.
6. Keep cross-source aggregation and numeric ranking as separate later decisions.

No schema, migration, repository, ViewModel, ranking weights, recommendation UI, or application code is authorized or implemented by this design section.


## 12. Explicit feedback state lifecycle — proposed v0.1

### 12.1 State model

Treat the four actions as three independent state dimensions scoped to one exact source entry:

- **Preference stance:** one of Neutral (no active preference), More like this, or Not interested. More like this and Not interested are mutually exclusive; setting either replaces the other.
- **Already read:** an independent boolean correction. It does not imply a preference stance.
- **Hidden:** an independent boolean presentation suppression. It does not imply a preference stance.

This prevents contradictory positive and negative preference states while allowing a title to be marked Already read or Hidden independently. For example, a title can be More like this and Already read, or Not interested and Hidden.

### 12.2 State transitions

- Selecting More like this sets the preference stance to More like this.
- Selecting Not interested sets the preference stance to Not interested.
- Clearing either preference stance returns it to Neutral; selecting the opposite stance replaces it.
- Selecting Already read toggles only the Already read state.
- Selecting Hide toggles only the Hidden state.
- Undo/clear for one dimension must not reset the other dimensions.
- A repeated selection of the currently active state is idempotent.
- Every successful change records a local update timestamp for ordering and support/debugging; timestamps are not preference strength and do not decay a preference automatically.
- A failed write must return a visible failure/retry outcome. UI must not optimistically claim that the action was saved.

### 12.3 Scope and conflict precedence

All four actions attach to one exact source entry in v0.1. They do not propagate to another extension entry or metadata-provider work identity.

Candidate eligibility applies this precedence:

1. Hidden: suppress from Home recommendation surfaces.
2. Not interested: exclude from recommendation candidates.
3. Already read: exclude from unread-discovery candidates, but do not treat as negative taste.
4. More like this: preserve as an explicit positive reason; it cannot override Hide or Not interested.
5. Neutral: no explicit preference reason.

If a user changes a state later, the latest successful action for that same dimension is authoritative. There is no accumulating event score, decay, or hidden automatic conflict resolution.

### 12.4 Deletion, library changes, and retention

- Removing a title from the Library is not the same as deleting its source entry and must not clear explicit feedback.
- Clearing/rebuilding the derived profile never deletes feedback.
- Deleting all Yomira feedback is a separate user-controlled operation.
- Source-entry cleanup is unresolved: Mihon can remove non-library source rows during normal cleanup. The future implementation must choose between preserving an orphaned feedback record with a stable source-entry identity or explicitly deleting it under a clearly disclosed cleanup policy. A cascading foreign key must not silently decide this product behavior.
- Uninstalling an extension must not be treated as a user request to clear feedback.
- Feedback remains local. It is not automatically uploaded or included in Mihon's existing backup/export payload.

### 12.5 Backup and restore policy

For the first persistent-feedback implementation:

- Do not silently add Yomira feedback to an existing Mihon backup format.
- Do not upload feedback to a cloud account or third-party tracker.
- Preserve local feedback across ordinary app updates and database migrations.
- A dedicated user-initiated export/import can be designed later, with an explicit privacy warning and conflict policy. It is not required for the first local prototype.
- Until a dedicated export exists, document that reinstalling or clearing app data may remove local Yomira feedback. Do not imply that Mihon backup restores it.

### 12.6 Required state-machine tests

Before persistent feedback ships, cover at least:

- Neutral → More like this → Neutral.
- Neutral → Not interested → Neutral.
- More like this → Not interested and the reverse.
- Each preference stance combined independently with Already read and Hidden.
- Undoing one dimension preserves the other two.
- Repeating an active action is idempotent.
- Hidden and Not interested eligibility precedence over More like this.
- Already read excludes only the unread-discovery candidate path.
- Library removal does not clear feedback.
- Source-entry cleanup follows the explicitly selected retention policy.
- Incognito active at the action boundary rejects feedback persistence.
- Storage failure is surfaced and never shown as a successful save.

No concrete SQL table, primary key, foreign-key behavior, migration, or backup format is selected by this conceptual state model.


## 13. Source-entry cleanup and Mihon backup audit — 2026-12-26

### 13.1 Library removal is not database deletion

The inspected library and manga-detail paths remove an entry from the Library by updating its favorite timestamp to null (UpdateManga.awaitUpdateFavorite(..., false) / MangaUpdate.favoriteAt = null). The manga row remains in the local manga table as a non-library source entry. Removing downloaded files is a separate, optional action.

Therefore, simply unfavoriting a manga must **not** delete Yomira feedback. It is a Library membership change, not a request to forget the user's Home feedback.

### 13.2 Clear Database is destructive source-entry cleanup

The Advanced → Clear Database flow lists sources with non-library manga and calls MangaRepository.deleteNonLibraryManga(sourceIds, keepReadManga). The SQL deletes rows where:

- user_favorite_at IS NULL;
- source_id is one of the selected sources; and
- either the user disabled keeping read manga, or no chapter is marked read and no chapter has user_last_page_read != 0.

The default confirmation state keeps read manga. The read-preservation predicate is based on chapter read/last-page state, not a direct history-table query.

Deleting a manga row cascades to its chapters. Chapter deletion in turn cascades to history; manga deletion also cascades directly to history, manga-category links, tracker rows, and excluded-scanlator rows. After the cleanup, the flow calls HistoryRepository.deleteResetHistory(), which removes history rows whose read_at was reset to null. The cleanup does not delete the category definitions themselves.

This means a feedback row keyed only by the local manga.id and protected by ON DELETE CASCADE would be silently lost during Clear Database. A feedback row with no foreign key can survive, but must have a stable, source-scoped identity and explicit orphan/reconnection rules.

### 13.3 What a Mihon backup actually includes

The inspected backup creator builds its manga input from:

- All current favorites/library entries; plus
- Non-library entries selected by getReadMangaNotInLibrary(), but only when the readEntries option is enabled.

That query includes a non-library manga when at least one chapter has user_read = 1 or user_last_page_read != 0. Merely existing in a source database is not enough. Non-library, unread, zero-progress source entries are omitted.

The libraryEntries option gates the entire manga-entry stream; the non-library/read-entry option is subordinate to it. Backup options separately control chapter state, tracker state, history, categories, app settings, extension stores, and source settings. History is serialized by chapter URL and requires chapter rows to be loaded; if a chapter no longer exists, its history item is omitted.

Backup manga records contain the source ID and source URL, not the local database manga primary key. They serialize selected manga metadata and, depending on options, chapters, category order references, tracker state, history, and related Mihon data. The current backup model has no Yomira Home feedback field/table.

Automatic backups retain at most four files matching the app's backup filename pattern in the configured backup directory; older matching files are deleted before a new automatic backup is created. This is backup rotation, not a durable guarantee for custom Yomira data.

### 13.4 Restore behavior and identity implications

Restore processes only the manga entries present in the backup when the Library restore option is enabled. For each entry, it looks up an existing local manga by the pair (source_id, remote_url):

- If found, the existing row is merged/updated.
- If not found, a new local manga row is inserted and receives a new local database ID.
- Chapters are matched by chapter URL within that manga. Read/bookmark/page progress is merged conservatively; history is matched through chapter URLs.
- The restore path adds or merges supplied entries. It does not act as a mirror operation that deletes unrelated local manga absent from the backup.

Consequently, local manga.id is not a portable backup identity. The pair (source_id, remote_url) is the current Mihon source-entry lookup identity used by restore, but it is still source-specific and may become orphaned if the source URL changes or source identity changes. It is not a canonical cross-source work identity.

### 13.5 Proposed feedback persistence implications

For the first Yomira feedback store:

1. Do not use a cascading foreign key to manga.id as the sole retention mechanism.
2. Keep Library removal separate from feedback deletion.
3. Treat Clear Database as an operation that can orphan feedback, not as an implicit user request to erase it.
4. Preserve feedback in local storage across source-entry cleanup, app updates, and ordinary database migrations. Reconnect it to a restored manga only when the exact source-entry identity is confirmed.
5. Do not fuzzy-match feedback to a new entry by title, author, cover, or chapter resemblance.
6. Define a user-visible way to inspect and remove orphaned feedback, and an explicit "clear all Home feedback" action.
7. Keep feedback out of Mihon's existing backup format for the first implementation. A dedicated Yomira export/import can be designed separately; automatic backup rotation means it must not be the only recovery mechanism.
8. If dedicated export/import is later added, define versioning, identity validation, conflict/merge behavior, privacy warning, and how orphaned source entries are represented.

The current evidence supports a **non-cascading, source-entry-scoped feedback record** as the safer direction, but does not yet approve its concrete primary key or SQL schema. A future stable Yomira source-entry token may be warranted if source URLs can change; this must be resolved before migration.

No application code, database schema, migration, backup format, or cleanup behavior was changed by this audit.
