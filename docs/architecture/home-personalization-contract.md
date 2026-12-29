# Home Personalization Foundation

**Status:** Design contract v0.3; local profile, candidate eligibility, and evidence explanations implemented in `feature/home-intelligence-v01` pending validation/review.
**Baseline:** `main` at `d81e2a8eeed106c482bc6e6d513fbd9d238c1d9b`
**Working branch:** `feature/home-intelligence-v01`
**Decision authority:** Nyx
**Scope:** Existing local data, incognito boundary, signal semantics, and the minimum contract needed before implementing personalized Home recommendations.

> This document distinguishes verified repository behavior from proposed Yomira behavior. It does not claim that a recommendation profile, global manga identity, feedback controls, or ranking engine already exists.

## 1. Executive decision

Yomira now has a dedicated local explicit-feedback model and enough curated library metadata to begin a conservative personalization foundation. It still does not have a trustworthy cross-source work identity.

The first personalization implementation must therefore be **local, read-only, explainable, and conservative**:

- Reuse Mihon's existing local state through narrow read-only queries.
- Keep explicit user curation separate from behavioral observations.
- Never interpret reading activity alone as a like/dislike.
- Exclude incognito reading at the point where reading state is recorded; do not attempt to infer or reconstruct it later.
- Do not merge source-specific manga entries into one work without a separately verified identity mapping.
- Keep the existing Home sections and reader functional when personalization has no data or fails.

No persisted profile table, metadata provider, numeric ranking weights, recommendation selector, or personalized Home UI is included in v0.1. The profile is computed on demand from existing local repositories.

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
5. **Explicit feedback — implemented and merged.** The Yomira-owned feedback repository stores mutually exclusive preference stance plus independent Already read and Hidden dimensions, with exact source-entry identity and Incognito write policy. See the implementation checkpoints in §§22–23.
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
- Source-entry cleanup and orphan retention are resolved at the domain-contract level in §§14–15: feedback survives source-row deletion, becomes orphaned when its exact source-entry pair is absent, and is deleted only by explicit user action. SQLDelight representation and migration remain unselected. A cascading foreign key must not silently decide this product behavior.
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

The current evidence supports a **non-cascading, source-entry-scoped feedback record**. Sections 14–15 now define its domain identity and orphan lifecycle: an opaque Yomira feedback-record ID plus exact `(source_id, remote_url)` binding, with explicit user-confirmed rebind for changed identities. No concrete SQL primary key, table, foreign key, or migration is approved.

No application code, database schema, migration, backup format, or cleanup behavior was changed by this audit.


## 14. Formal feedback subject identity — proposed v0.2

This section defines the identity contract before any SQLDelight table, key, index, or migration is selected. It is a domain-level design decision, not a schema specification.

### 14.1 Two identities, two responsibilities

Yomira must distinguish:

1. **Feedback record identity** — a Yomira-owned, opaque, immutable identifier for one feedback record. It remains stable when the record becomes orphaned or is explicitly rebound to another source entry. It is not derived from manga metadata, source IDs, URLs, or local database row IDs.
2. **Source-entry identity** — the exact source-scoped key used to decide which installed/local Mihon manga entry the feedback refers to.

The source-entry identity for v0.1 is the ordered pair:

`(source_id, remote_url)`

This is the same pair used by the current Mihon repository lookup and backup restore path. It is source-specific, not a canonical work identity.

A local `manga.id` is only a transient row locator. It must never be the durable feedback subject identity, the feedback record primary identity, or a portable import/export identity.

### 14.2 Exact-key semantics

For automatic attachment and reconciliation:

- Compare both `source_id` and `remote_url`.
- Compare the stored `remote_url` exactly as supplied by the source entry. Do not lowercase, trim, decode, normalize path segments, remove query parameters, rewrite hostnames, or otherwise canonicalize it.
- Do not match by URL alone or source ID alone.
- Do not use title, alternate title, author, artist, cover URL/image, genres, chapter URLs, tracker IDs, or textual similarity as identity evidence.
- Do not infer equivalence across extensions or sources.
- Do not treat a source display name or language as a substitute for `source_id`.

The exact pair is a **Mihon source-entry lookup identity**, not a guarantee that the extension's underlying content will never change. Extension/source maintainers may preserve or change source IDs as part of their own migration policy. Yomira must therefore retain the exact original pair and require explicit user confirmation for any changed pair.

### 14.3 Source ID continuity limitation

The inspected Yomira domain `Source` model exposes numeric ID, name, language, and related presentation fields; the source repository maps the extension source ID directly into that model. It does not expose an independent immutable extension-package identity in the domain source model.

The extension ecosystem's source declaration documentation states that a source ID may be generated from name, language, and version seed unless an explicit ID is configured. A rename or language change can therefore change source identity unless the extension author deliberately preserves the ID. This is external extension behavior, not a guarantee Yomira can enforce.

Consequences:

- `source_id` is required for exact source-entry matching but must not be described as globally permanent.
- Yomira must not silently transfer feedback when only the source ID changes, even if the URL is identical.
- A future richer source-identity adapter may improve continuity, but it must be separately audited and must not weaken exact-match safety.
- No package-name or source-name heuristic is approved as an automatic migration rule.

### 14.4 Feedback record invariants

One logical feedback record represents one source-entry subject and owns the three independent state dimensions already defined in §12:

- Preference stance: Neutral / More like this / Not interested.
- Already read: boolean.
- Hidden: boolean.

The feedback record identity is stable for the record's lifetime. Its source-entry binding is immutable during ordinary state changes and changes only through an explicit, confirmed rebind operation.

Required invariants:

1. At most one active feedback record may be bound to an exact source-entry pair.
2. A record can exist when no matching manga row exists.
3. Removing a manga from the Library does not detach or delete the record.
4. Deleting the manga row does not delete the record.
5. A local manga row may be associated at read time by exact pair lookup; a persisted foreign key to `manga.id` is not required by this contract.
6. State changes do not change the feedback record identity or source-entry identity.
7. A record with all three dimensions reset to neutral/false may be deleted as an explicit user action; merely rebuilding a profile must not delete it.
8. Rebinding preserves the feedback record identity and all three state dimensions, while replacing its source-entry binding only after confirmation.
9. Rebinding must not overwrite or merge another record silently.
10. Preference-evidence mutations (create/update/rebind) are blocked while Incognito is active at the persistence boundary. Explicit deletion and Clear All are data-management actions, are serialized with feedback writes, and remain available during Incognito.

A Yomira-generated UUID is recommended as the opaque feedback record identifier. It is a local record identifier only; it does not prove content equivalence and is not a substitute for the source-entry pair.

### 14.5 Binding and attachment states

Attachment is derived from exact lookup, not from a permanent foreign key:

- **Attached:** exactly one current manga row has the stored `(source_id, remote_url)` pair.
- **Orphaned — entry missing:** no current manga row has the exact pair.
- **Conflict:** more than one row resolves to the pair, or more than one feedback record claims the same active pair. This should be impossible under the current manga uniqueness constraint and the proposed write invariant, but must be detected defensively.
- **Source unavailable:** the manga row still exists and the feedback remains attached, but the extension/source implementation is missing or represented by a stub. This is not an orphan.
- **Needs user rebind:** the user has identified a replacement source entry whose pair differs from the stored pair. It is a pending user decision, not an automatic match.

The system must not guess why an entry is missing. A missing row may result from Clear Database, restore options, source cleanup, URL changes, or other lifecycle events. Unless an operation provides reliable causal evidence, the UI should say only that the original source entry is not currently present.

### 14.6 Rebind contract

A rebind is an explicit user-authorized change from one exact source-entry pair to another.

Before committing a rebind, Yomira must:

1. Show the old stored source identity and the selected current target entry.
2. Explain that the target is not proven to be the same work; the user is asserting the association.
3. Check that the target manga row still exists and its pair has not changed since selection.
4. Check that no other feedback record is already bound to the target pair.
5. Require a second explicit confirmation.
6. Preserve the original feedback record ID and all feedback dimensions.
7. Evaluate Incognito for both the stored old identity and the current target identity. The old identity must be recoverable even when its extension is no longer loaded.
8. Record the new exact pair and the rebind timestamp for audit/debug purposes.
9. Make the operation atomic: either the binding changes completely or nothing changes.

If the target is already bound to another feedback record, do not merge, overwrite, or auto-delete either record. Present a conflict requiring a separate, explicitly designed resolution flow. The first implementation may simply disallow rebind into an occupied target.

The old source-entry pair may be retained as non-authoritative rebind history for diagnostics, but it must not remain an automatic alias. Otherwise a future entry reusing the old pair could incorrectly attach to a record that has already been moved.

### 14.7 No automatic migration across changed identities

Automatic reconciliation is allowed only for an exact pair match.

The following are not sufficient to reconnect feedback:

- Same URL with a different source ID.
- Same source ID with a different URL.
- Same extension display name or language.
- Same title, author, artist, cover, genres, or chapter list.
- A tracker or metadata-provider identity.
- A source migration suggestion or duplicate-title result.

If an extension changes its source ID or URL, the existing feedback remains orphaned until the user explicitly rebinds it. This is intentionally conservative: a visible orphan is safer than silently applying preference or exclusion to a different work.

### 14.8 Identity versioning and future portability

The conceptual identity namespace is versioned as `mihon-source-entry/v1`. The persisted feedback record also captures source kind and, for extension entries, the extension package name as Incognito-policy context. This package snapshot is not part of the source-entry key and must never be used for automatic cross-source matching.

A future dedicated Yomira export/import format must include:
- Export format version.
- Feedback record ID.
- Identity namespace/version.
- Exact source ID and URL.
- The three feedback dimensions and their timestamps.
- Optional explicit rebind history, if approved.
- Import validation and conflict reporting.

Import must not trust a local manga row ID from another installation. It must resolve the exact source-entry pair against the receiving installation. Unmatched records remain orphaned. Duplicate IDs or target-pair collisions must be reported, never silently merged.

Ordinary Mihon backups remain unchanged and do not contain Home feedback. The local UUID and source-entry pair do not provide recovery after uninstall or app-data loss; dedicated export/import is a separate future capability.

## 15. Formal orphan lifecycle and reconciliation — proposed v0.2

### 15.1 Lifecycle

A feedback record follows this conceptual lifecycle:

1. **Created and attached:** feedback is created from a real persisted manga entry; Yomira captures its exact source-entry pair.
2. **Attached:** the exact pair continues to resolve to a current manga row.
3. **Orphaned:** the exact pair no longer resolves. The feedback record and all state dimensions remain intact.
4. **Reattached automatically:** a later database restore or source-entry insertion recreates the exact pair. The record becomes attached without changing its feedback ID or state.
5. **Rebound by user:** the user explicitly selects and confirms a different source-entry pair. The record becomes attached to the new pair.
6. **Deleted by user:** the user explicitly deletes this record or uses a separately confirmed Clear All Home Feedback action.

There is no time-based expiry, automatic orphan cleanup, or automatic deletion after extension uninstall, Library removal, Clear Database, profile rebuild, or backup restore.

### 15.2 Reconciliation triggers

The implementation may reconcile lazily when Home/profile/orphan-management data is read. It should also refresh after known lifecycle boundaries:

- Completion of Clear Database.
- Completion of Mihon backup restore.
- Insertion of a source manga entry.
- A source list/package change that may affect source availability.
- Opening the Home Feedback management surface.

A trigger is an opportunity to refresh attachment state, not permission to rewrite the stored identity. The implementation must avoid full database scans on every Home recomposition; use bounded/index-supported exact lookups or a batched reconciliation query.

### 15.3 Deterministic reconciliation algorithm

For each feedback record:

1. Read its stored identity namespace and exact `(source_id, remote_url)` pair.
2. Query the current manga table using both fields.
3. If exactly one row is found, classify the record as Attached and expose that row as the current local locator.
4. If no row is found, classify it as Orphaned — entry missing. Preserve the record unchanged.
5. If more than one row is found, classify it as Conflict, exclude it from recommendation candidate matching, and surface it for diagnosis.
6. Do not inspect descriptive metadata to break ties.
7. Do not mutate the feedback identity as a side effect of reconciliation.

Because the current manga table has a unique constraint on `(source_id, remote_url)`, step 5 is defensive protection against future migrations, imported corruption, or an unexpected schema change.

### 15.4 Lifecycle behavior matrix

| Event | Expected feedback behavior |
|---|---|
| Remove from Library | Remains attached; no state change |
| Optional downloaded-file deletion | No state change |
| Extension uninstall / source becomes stub | Remains attached if manga row exists; mark source unavailable separately |
| Clear Database deletes manga row | Becomes orphaned; preserve all feedback |
| Clear Database retains manga row | Remains attached |
| Mihon restore recreates same source ID + URL | Automatically reattaches by exact pair, even if local manga ID differs |
| Mihon restore omits the entry | Remains orphaned |
| Source ID changes | Remains orphaned; no automatic match |
| Remote URL changes | Remains orphaned; no automatic match |
| Same title/cover appears in another source | Remains orphaned; no automatic match |
| Profile rebuild | No feedback mutation |
| App update / SQLDelight migration | Preserve feedback and identity |
| App data cleared / uninstall | Feedback may be lost; Mihon backup does not restore it |
| User-confirmed rebind | Preserve record ID and states; replace exact pair atomically |
| User deletes one orphan | Delete only that feedback record |
| User selects Clear All Home Feedback | Delete all feedback after explicit confirmation |

### 15.5 Orphan management requirements

The first UI that exposes orphan management must:

- Clearly distinguish source unavailable from source entry missing.
- Show the stored source ID and URL in a human-readable, privacy-conscious way; avoid exposing arbitrary full URLs in Home cards.
- Allow the user to inspect the orphan's retained feedback dimensions.
- Allow explicit deletion of one orphan.
- Allow explicit rebind to a current manga entry through the confirmation contract in §14.6.
- Provide a separate Clear All Home Feedback action.
- Never imply that an orphan was automatically matched to a similar title.
- Avoid requiring a user to understand local database IDs.

No automatic orphan cleanup is allowed. Orphans may remain indefinitely until the user rebinds or deletes them.

### 15.6 Recommendation/profile behavior

- Orphaned feedback is retained but is not attached to any current candidate and must not affect ranking, exclusion, or presentation of a different source entry.
- Attached feedback applies only to the exact source-entry pair.
- Source-unavailable but attached entries retain their feedback; they simply cannot produce candidates until a usable source entry is available.
- Conflict records are excluded from personalization until resolved.
- Already read and Hidden retain their independent semantics; orphan status does not convert them into a negative preference.
- Cross-source propagation remains out of scope until a separately confirmed Manga Identity mapping exists.

### 15.7 Required reconciliation tests

Before implementation is considered ready, test:

- Exact pair attaches after initial creation.
- Same pair reattaches after manga row deletion and reinsertion with a different local ID.
- Source ID-only mismatch remains orphaned.
- URL-only mismatch remains orphaned.
- Case, query, fragment, slash, percent-encoding, and whitespace differences are not normalized into a match.
- Similar title/author/cover in another source does not attach.
- Missing extension with existing manga row is Source unavailable, not orphaned.
- Duplicate feedback target pair is rejected.
- Defensive duplicate manga pair is surfaced as Conflict.
- Rebind preserves feedback ID and all state dimensions.
- Rebind collision changes nothing.
- Reconciliation is idempotent and never changes feedback timestamps or stance.
- Clear Database does not delete feedback.
- Restore with exact pair reattaches; restore without pair leaves orphan.
- Incognito blocks create/update/rebind at the persistence boundary.
- Orphan deletion removes only the selected record.
- Clear All requires explicit confirmation and is separate from profile rebuild.

No SQLDelight schema, migration, DAO, repository, UI, export/import format, or runtime behavior is selected by this contract.

## 16. SQLDelight storage options review — not selected

This section maps the domain contract in §§14–15 to SQLDelight/SQLite storage alternatives. It compares persistence shapes and their consequences. It does **not** approve a final schema or authorize a migration.

### 16.1 Verified database constraints and migration baseline

The inspected branch currently has:

- SQLDelight 2.4.1 with SQLite 3.38 dialect.
- Source schema files under data/src/main/sqldelight/tachiyomi/data/.
- Sequential migrations through data/src/main/sqldelight/tachiyomi/migrations/22.sqm.
- A unique constraint on manga(source_id, remote_url); exact source-entry lookup uses both fields.
- Local manga.id primary key. Related tables such as chapter, history, manga_track, manga_category, and excluded_scanlator use local manga IDs, with several ON DELETE CASCADE relationships.
- PR validation includes ./gradlew verifySqlDelightMigration.

Migrations 19 and 22 rebuild existing manga/chapter tables and recreate dependent views. A feedback feature should avoid touching those core tables unless a concrete requirement makes it unavoidable.

### 16.2 Storage alternatives

#### Option A — one independent feedback table (recommended candidate)

One row stores one feedback record, its opaque record ID, exact source-entry identity, three state dimensions, and timestamps.

Conceptual shape only:

- feedback_id: opaque Yomira-generated UUID text, primary key.
- identity_namespace: identifies the source-entry identity contract, initially mihon-source-entry/v1.
- source_id and remote_url: exact source-entry pair, both NOT NULL.
- preference_stance: constrained to neutral, more_like_this, or not_interested.
- already_read and hidden: constrained boolean values.
- created_at, updated_at: local timestamps. A separate rebound_at is optional if the product needs to distinguish a rebind from an ordinary state update.

A unique constraint on (source_id, remote_url) enforces one feedback record per exact current source-entry pair. The namespace remains metadata for interpreting the identity contract; it should not permit duplicate feedback records for the same exact pair merely because a future namespace label changes. If future identity semantics require more than one subject per source entry, that requires a separate explicit redesign.

Advantages:
- Smallest shape matching the one-record/one-subject domain model.
- Feedback survives manga deletion because it has no foreign key to manga.
- Exact lookup and orphan reconciliation use one composite unique index.
- Rebind updates the pair in place, preserving feedback_id and state.
- One transaction covers the binding and all state fields.
- No join is required to list orphan records.

Costs/limitations:
- Rebind history is not retained unless a separate audit/event table is later approved.
- A single updated_at does not tell which dimension changed; add per-dimension timestamps only if a real UI/debug requirement emerges.
- The source-entry pair remains subject to source ID/URL changes and requires manual rebind.

**Index consequence:** a unique constraint on (source_id, remote_url) creates the lookup/enforcement index. Do not add a second identical non-unique index. SQLite's default BINARY text comparison matches the contract's exact URL comparison; avoid NOCASE or URL-normalizing expressions.

#### Option B — feedback record plus separate binding table

Two tables: one for feedback state keyed by feedback_id, and one for its current source-entry binding, with a unique source-entry pair.

Advantages:
- Separates preference state from identity binding.
- Could support a future model where one feedback record has multiple identity bindings or where bindings have their own lifecycle.

Costs:
- Every read/write needs a join or coordinated queries.
- Rebind must update the binding table and validate state in a transaction.
- One-to-one binding adds an extra primary/unique key and more failure modes without a current product requirement.
- If one feedback record must have exactly one source-entry identity, the split is normalization without meaningful data duplication to remove.

This option is not justified for the first source-local implementation.

#### Option C — feedback table plus event/history table

A current-state table stores the latest three dimensions; an append-only event table records every action/rebind.

Advantages:
- Full audit history and possible undo/history UI.
- Easier to inspect how a state changed over time.
- Could support future synchronization/conflict resolution if multi-device support is explicitly introduced.

Costs:
- More storage and more write paths.
- Requires event ordering, idempotency, retention, replay rules, and transactionally consistent projection updates.
- Reconciliation and rebind need careful event semantics.
- The current product contract does not require an activity timeline or multi-device sync.

Do not introduce event sourcing merely to preserve the current state. A dedicated history table can be added later if an actual product requirement appears.

#### Option D — feedback row with nullable manga_id foreign key plus durable source identity

The record stores the exact source-entry pair and also a nullable local manga row ID. The FK could use ON DELETE SET NULL.

Advantages:
- Direct pointer to the currently attached row.
- Deleting a manga row can null the pointer without deleting feedback.

Costs:
- Duplicates information already resolvable through the unique source-entry pair.
- Requires reconciliation to refresh the cached local ID after restore.
- Adds an FK dependency and a second attachment invariant: the local ID must still refer to the row with the stored source pair.
- ON DELETE RESTRICT would block Clear Database; ON DELETE CASCADE would lose feedback; SET NULL is safer but still adds coupling.
- More complex migration and test surface for little benefit at the current scale.

If a cached local ID is ever justified for measured performance, it should be explicitly treated as a nullable cache, not identity. It is not needed for the first version.

#### Option E — source-entry pair as the feedback primary key, without a separate feedback ID

The composite pair itself identifies the feedback row.

Advantages:
- Very small schema and natural uniqueness.

Costs:
- Rebind changes the primary identity rather than preserving the stable Yomira feedback record ID.
- It conflates the record's lifecycle identity with a mutable source-entry binding.
- A future export/import or explicit rebind history becomes harder to reason about.

This conflicts with the approved domain contract and should be rejected.

### 16.3 Foreign-key decision matrix

| Relationship to manga | Deletion behavior | Assessment |
|---|---|---|
| No FK | Feedback row remains; exact lookup derives orphan state | Best fit; no hidden lifecycle coupling |
| ON DELETE CASCADE | Feedback is deleted with manga | Rejected; violates retention contract |
| ON DELETE RESTRICT | Manga cleanup fails while feedback exists | Rejected; blocks existing Clear Database behavior |
| ON DELETE SET NULL plus stored source pair | Feedback survives with detached local pointer | Viable only if a cached local pointer is later proven necessary; unnecessary initially |

The feedback record must not reference the local manga row through a mandatory FK. The pair is sufficient to derive attachment state.

### 16.4 Unique-index and conflict semantics

The proposed single-table candidate needs:

1. Primary key uniqueness for feedback_id.
2. A unique composite constraint for (source_id, remote_url).
3. Non-null source identity fields.
4. Explicit state-value checks for the preference enum and boolean dimensions.

Do not create a partial unique index only for non-neutral rows: neutral/cleared feedback records still occupy the source-entry identity and must not allow a second record to be inserted.

A rebind to an occupied pair must fail at the database uniqueness boundary even if application-level preflight checks passed. The repository must translate that constraint failure into a visible conflict result; it must not merge or overwrite records.

### 16.5 Rebind transaction requirements

A rebind must execute as one SQLDelight database transaction:

1. Re-read the selected target manga row by exact source_id and remote_url inside the transaction. Do not trust a stale UI selection.
2. Read the feedback record by feedback_id and verify its expected old pair. This is an optimistic-concurrency guard against a second action changing the record.
3. Verify the target pair is not already claimed by another feedback record.
4. Update only the record's identity binding and rebind/update timestamp. Do not rewrite its preference, Already read, Hidden, or feedback ID.
5. Let the unique composite constraint provide the final race-safe collision guard.
6. Commit only if every check and update succeeds. Any missing target, stale old pair, or uniqueness failure rolls the transaction back completely.

The repository should return typed outcomes such as success, target-missing, stale-record, and target-already-bound. Do not surface raw SQL exceptions as the user-facing result.

The Incognito guard remains a separate persistence-boundary requirement: create/update/rebind must reject while Incognito is active. A database transaction alone does not make a preference check atomic with an external preference store; the implementation must define and test its action/persistence gate before shipping.

### 16.6 Migration path and blast radius

If Option A is selected later, the lowest-risk migration path is:

- Add one new SQLDelight source file for the Yomira feedback table and its queries.
- Add the next sequential migration after the current 22.sqm (expected filename 23.sqm only if the current migration head remains 22 at implementation time).
- Create the new table and its unique constraint/index in that migration.
- Do not alter manga, chapter, existing views, or Mihon backup models.
- Do not add a foreign key to manga.
- Validate migration from the existing schema with verifySqlDelightMigration, plus state/identity/rebind tests and SQLite foreign-key/integrity checks where relevant.
- Recheck the current migration head immediately before implementation; never assume 22 remains current after branch integration.

Because no existing feedback data exists in the current app, the initial migration should be additive and should not attempt to infer or backfill feedback from favorites, categories, history, or other weak signals.

A later schema change should use the next sequential migration and preserve all feedback rows. Avoid rebuilding core Mihon tables to evolve this independent feature.

### 16.7 Selected v0.1 storage design — Option A

**Selected implementation shape:** one independent feedback row with a stable Yomira-owned ID, exact source-entry pair, no foreign key to `manga`, and one current-state record per exact pair.

The implementation uses these fields:

- `feedback_id TEXT PRIMARY KEY`: opaque UUID generated by Yomira; stable across orphaning and future confirmed rebind.
- `identity_namespace TEXT NOT NULL`: currently `mihon-source-entry/v1`.
- `source_id INTEGER NOT NULL` and `remote_url TEXT NOT NULL`: exact, source-scoped identity; unique together using SQLite's default BINARY text comparison.
- `preference_stance TEXT NOT NULL`: constrained to `neutral`, `more_like_this`, or `not_interested`.
- `already_read INTEGER NOT NULL` and `is_hidden INTEGER NOT NULL`: constrained booleans, default false.
- `created_at_epoch_ms`, `updated_at_epoch_ms`: local millisecond timestamps.
- `rebound_at_epoch_ms INTEGER NULL`: reserved for a later explicit rebind operation; no automatic rebind is implemented.

No foreign key or persisted local `manga.id` is used. Attachment is derived by a LEFT JOIN on the exact pair; absence of a matching row means the feedback remains present and is classified as orphaned. A single unique composite constraint enforces one feedback record per source-entry pair.

The initial implementation deliberately does not add an event/history table, per-dimension timestamps, cross-source identity, backup serialization, or automatic backfill from existing Library/read data. Rebind remains a later operation and must follow §14.6's transactional confirmation contract.

This is the selected schema for implementation review on the feature branch. It is additive and does not modify Mihon manga/chapter tables or backup wire formats.


## 17. SQLDelight transaction API and Incognito persistence-boundary audit

This section records an implementation audit against the current repository and SQLDelight 2.4.1 runtime API. It does not select feedback column names or authorize a migration.

### 17.1 Verified SQLDelight transaction API

The repository configures SQLDelight with `generateAsync = true` and depends on SQLDelight 2.4.1 async/coroutines extensions. The generated database is used through suspending calls in data repositories.

The version-pinned SQLDelight 2.4.1 `Transacter.kt` exposes `SuspendingTransacter.transaction` and `transactionWithResult`. Its transaction receiver supports:
- `rollback()` for a transaction with no result.
- `rollback(returnValue)` for a transaction that must return a typed result after rollback.
- `afterCommit { ... }` and `afterRollback { ... }` callbacks.
- Nested transactions scoped to the current transaction.

The implementation catches any `Throwable` thrown inside the transaction body, ends the transaction as unsuccessful, and rethrows it after rollback cleanup. A transaction object must not escape its lambda or its owning thread. The official version-pinned API source is https://raw.githubusercontent.com/sqldelight/sqldelight/2.4.1/runtime/src/commonMain/kotlin/app/cash/sqldelight/Transacter.kt and the corresponding guide is https://raw.githubusercontent.com/sqldelight/sqldelight/2.4.1/docs/common/transactions.md.

### 17.2 Verified repository patterns

Existing source examples:
- `MangaRepositoryImpl.setMangaCategories`: suspending `database.transaction` groups delete + inserts.
- `MangaRepositoryImpl.setExcludedScanlators`: transaction groups read/compare/insert/delete.
- `MangaRepositoryImpl.partialUpdate`: batch updates in one transaction.
- `MangaRepositoryImpl.insertNetworkManga`: `transactionWithResult` returns a mapped list from a batch.
- `ChapterRepositoryImpl.updateFromRemote`: `transactionWithResult` groups removals, reads, inserts, and updates.
- `TrackRepositoryImpl.upsertValues`: batch upserts in one transaction.

This establishes that the project already uses the exact transaction primitives needed for a feedback repository. No custom transaction manager is required.

Error handling elsewhere is not uniform: some methods propagate database errors, some log and return Boolean, and `HistoryRepositoryImpl.upsertHistory` catches and suppresses exceptions. Feedback persistence must not silently suppress failures or treat them as success. Cancellation must be rethrown, not converted to a storage error.

### 17.3 Rollback and rebind implementation implications

A typed rebind operation can use `database.transactionWithResult` and call `rollback(RebindResult.TargetMissing)`, `rollback(RebindResult.StaleRecord)`, or `rollback(RebindResult.TargetAlreadyBound)` after any earlier reads/writes in that transaction. A thrown SQL constraint exception also causes rollback automatically.

The unique source-entry constraint remains the final collision guard. Application preflight checks improve the user-facing result but are not a replacement for the database constraint.

Required tests:
1. Seed a feedback row; in one transaction update its binding, then invoke typed rollback. Verify the old pair and every state field remain unchanged.
2. Throw a sentinel exception after the first write. Verify the exception propagates and the transaction leaves no partial state.
3. Register `afterRollback` and `afterCommit`; verify only the matching callback runs.
4. Rebind to a pair already held by another feedback row. Verify conflict result and that both records remain unchanged.
5. Simulate stale expected old identity and missing target. Verify rollback and no mutation.
6. Cancel a suspending transaction after a write. Verify rollback and cancellation propagation.
7. Verify observers/queries only see committed state, not intermediate transactional writes.

### 17.4 Current Incognito implementation boundary

Verified current behavior:
- `GetIncognitoState.await(sourceId)` checks global `BasePreferences.incognitoMode`; for a non-null source it resolves the extension package through `ExtensionManager` and checks membership in `SourcePreferences.incognitoExtensions`.
- `GetIncognitoState.subscribe(sourceId)` combines global preference changes, per-extension preference changes, and extension package flow changes.
- `await` is a point-in-time read, not a lock or transaction with the SQL database.
- When `ExtensionManager.getExtensionPackage(sourceId)` returns null, `await` currently returns false after the global check; the per-extension preference cannot be resolved from that source ID in this state.
- `ReaderViewModel.init` snapshots the result once into a Boolean. Reader progress/history/tracker paths later consult that cached Boolean. `ReaderActivity` observes only global Incognito changes and finishes when global mode changes to disabled; the inspected observer does not react to per-extension preference changes.
- `BasePreferences.incognitoMode` and `SourcePreferences.incognitoExtensions` are exposed as Preference properties. `ToggleIncognito` mutates the per-extension set. The audit has not yet established every mutation call site for the global and per-extension preferences; do not assume every writer passes through one coordinator.

The existing reader snapshot is not a safe implementation template for new Home feedback writes. A feedback write must re-evaluate the policy at its own persistence boundary rather than reusing a screen/reader initialization snapshot.

### 17.5 Layer boundary and concurrency limitation

The data module depends on domain and core modules, not on the app module. `GetIncognitoState` lives in app. The data repository must not import or directly depend on app classes.

A viable dependency direction is a small policy interface in domain, implemented/bound in app using `GetIncognitoState`, then injected into the data repository. The repository can invoke the policy immediately before its SQL mutation and fail closed for a confirmed Incognito state.

However, a policy read immediately before the transaction is still a snapshot. It cannot guarantee strict serialization against a concurrent preference change unless all relevant Incognito mutations and feedback writes participate in the same coordinator/lock. Current Preference properties are public, and the complete set of write call sites has not yet been proven to use a shared coordinator.

Therefore two possible product semantics must remain distinct:
- **Boundary snapshot semantics:** if Incognito is active when the repository checks immediately before the write, reject the write. A preference toggle racing after that check may not cancel an already-started transaction.
- **Strict serialized semantics:** Incognito toggles and feedback writes acquire the same coordinator; whichever obtains it first defines ordering. This requires routing every global and per-extension Incognito mutation through that coordinator and verifying no bypasses remain.

Do not claim strict serialized privacy until every preference mutation path is audited and covered by tests. The current evidence supports the boundary snapshot as an implementable minimum, but the stronger guarantee remains unproven.

### 17.6 Incognito test plan

Policy tests:
- Global Incognito enabled blocks every source.
- Global Incognito disabled + package in per-extension set blocks that source.
- Global disabled + package absent allows a known, resolvable non-Incognito source.
- Preference changes are reflected by the next write check.
- Extension package mapping changes are reflected by the next check.
- Unknown/unloaded extension behavior is explicit; current `GetIncognitoState.await` returns false for unresolved package after checking global mode. Decide whether feedback should preserve this behavior or use a stricter fail-closed rule before implementation.

Repository boundary tests:
- Active Incognito means create/update/rebind perform no feedback mutation.
- Inactive Incognito allows the mutation.
- Rebind checks both old and target source policy if source identity changes.
- A toggle between UI action creation and repository invocation is observed by the repository check.
- If strict serialized semantics are selected, race tests prove the shared coordinator orders preference toggles and SQL writes and no direct preference writer bypasses it.

### 17.7 Test infrastructure status — verified after PR #10

The merged repository now has a working real-SQLite JVM test harness in the data module:

- `data/build.gradle.kts` includes `testImplementation(libs.junit.jupiter)` and `testImplementation(libs.sqldelight.sqliteDriver)`.
- `data/src/test/java/tachiyomi/data/TestDatabaseFactory.kt` creates the generated database schema with `Database.Schema.synchronous().create(driver)` and production adapters.
- `SourceObservationRepositoryImplTest` uses `JdbcSqliteDriver(JdbcSqliteDriver.IN_MEMORY)` against that generated database.

This is sufficient infrastructure to begin repository tests against actual SQLite rather than mocked query calls. No additional driver dependency is needed for the first Home feedback repository tests. Migration validation remains a separate required check through `verifySqlDelightMigration`.

The earlier statement that the data module had no test driver is superseded by the merged Source Health integration.


## 18. Incognito mutation-path audit and strict-serialization feasibility

Audit date: 2026-12-27. This review distinguishes preference mutation paths from readers/observers and extension lifecycle changes. It does not modify Mihon behavior or implement a coordinator.

### 18.1 Verified mutation paths

**Per-extension preference**
1. UI: `presentation/browse/ExtensionDetailsScreen.kt` passes `viewModel.toggleIncognito`.
2. `ui/browse/extension/details/ExtensionDetailsViewModel.kt::toggleIncognito` obtains the loaded extension package name and calls `ToggleIncognito.await(packageName, enable)`.
3. `domain/source/interactor/ToggleIncognito.kt` updates `SourcePreferences.incognitoExtensions` using `getAndSet`.
4. `SourcePreferences.incognitoExtensions` is a public `Preference<Set<String>>` backed by PreferenceStore key `incognito_extensions`.

This is the explicit user-facing per-extension mutation path located in the inspected UI/use-case flow. The current `getAndSet` is a synchronous read-then-write, not an atomic read-modify-write across concurrent callers.

**Global preference**
1. `BasePreferences.incognitoMode` is a public `Preference<Boolean>` backed by key `incognito_mode`.
2. The global user-facing switch is exposed by `MoreScreen` and written by `MoreViewModel` through `PreferenceMutableState`; `MainActivity` also resets it to false on app relaunch.
3. No additional global enable switch was found in the inspected SettingsAdvanced, SettingsSecurity, or Reader settings.

**Backup restore is another real mutation path**
- `PreferenceBackupCreator.createApp` serializes app preferences except app-state keys and optionally private keys.
- `BasePreferences.incognitoMode` is created with `Preference.appStateKey("incognito_mode")`, so `PreferenceBackupCreator.createApp` excludes it from ordinary app preference backups.
- `SourcePreferences.incognitoExtensions` uses the ordinary key `incognito_extensions`, so it is included in app preference backups unless another backup filter excludes it.
- `PreferenceRestorer.restoreApp` calls generic `restorePreferences`; the Boolean and StringSet branches call `preferenceStore.getBoolean(key).set(value)` and `preferenceStore.getStringSet(key).set(value)`.
- Therefore backup restore can write `incognito_extensions` without passing through `ToggleIncognito`. The current backup format does not restore global `incognito_mode`.
- Source extension configurable preferences use a separate per-source SharedPreferences store; that is not the app-level `incognito_extensions` set.

### 18.2 Read-only consumers and behavior that must remain unchanged

- `GetIncognitoState.await/subscribe` reads global preference and, for a source, resolves extension package then checks the per-extension package set.
- `MainActivity` subscribes to effective Incognito for the current BrowseSourceRoute and displays the banner. It also observes global preference turning false and pops source-related routes. This global-off navigation behavior must remain as-is.
- `ReaderActivity` observes only global preference changes and finishes when global Incognito turns off.
- `ReaderViewModel` snapshots effective Incognito once during initialization and uses the cached value for progress/history/tracker write guards.
- `BrowseSourceViewModel` checks effective Incognito to avoid updating last-used source.
- `EditText.setIncognito` only adds/removes `IME_FLAG_NO_PERSONALIZED_LEARNING` while the global preference is true; it is an observer, not a writer.
- `ExtensionDetailsViewModel` observes the extension package's membership in `incognito_extensions`; its toggle callback is the per-extension writer.

A Home feedback coordinator must not change Reader's snapshot/lifecycle semantics, MainActivity navigation, banner behavior, or keyboard flag behavior as part of this feature. It should be an additional serialization boundary for feedback persistence and the existing Incognito mutation paths only.

### 18.3 Can strict serialization be added without changing Mihon behavior?

**Yes, as a narrow internal ordering mechanism, with a bounded implementation scope.** It can preserve the existing values, UI, reset-on-relaunch behavior, backup format, and route/reader behavior. It changes only the ordering of Incognito preference writes relative to feedback writes. It also prevents lost updates when two per-extension toggles race.

It is not enough to add a mutex only inside the feedback repository. Every known writer must use the same coordinator:

1. Global More switch: replace the direct `PreferenceMutableState` setter with a ViewModel setter that launches the write under the coordinator while retaining the existing observed state.
2. Per-extension toggle: make the toggle operation suspending and execute its read-modify-write under the coordinator.
3. MainActivity relaunch reset: execute the existing `set(false)` under the same coordinator, preserving its current timing relative to app launch.
4. App preference restore: coordinate the complete app-preference restore operation. The current backup can restore `incognito_extensions`, but not global `incognito_mode` because that key is app-state-prefixed. Protecting the whole restore call keeps its preference writes ordered with feedback without changing the backup representation.
5. Feedback create/update/rebind: acquire the same coordinator, read the effective Incognito inputs, and perform the SQL transaction before releasing it.

The coordinator must be a single app-scoped instance shared by all these paths and the feedback repository. Define its contract in a module both app and data can depend on (domain is the likely boundary); bind one implementation at the application root. Do not make data depend on app classes.

The UI toggle can remain behaviorally equivalent by launching the now-suspending toggle from the ViewModel scope; the existing StateFlow observation updates the switch after the preference write. Avoid blocking the main thread with `runBlocking`.

### 18.4 Strictness limits and conditions

This is strict serialization of **known Incognito preference mutations against feedback writes**, not a universal lock on every input that can affect effective Incognito.

- The preference objects are publicly mutable (`Preference<T>.set`). The repository scan found the concrete writers above, but the type system does not prevent a future direct setter from bypassing the coordinator. Encapsulate write access where practical and add a source-level guard/test or an explicit audit rule for new call sites.
- Extension lifecycle changes are not serialized by the Incognito preference coordinator itself. The feedback implementation adds a separate ExtensionManager lifecycle lease, held across source identity resolution, Incognito preference evaluation, and the SQL transaction. This lease uses ExtensionManager's existing `loadMutex`; see §19.3 and §22.2. The two locks protect different mutation domains and are acquired in a fixed order.
- `GetIncognitoState.await(sourceId)` currently returns false when a non-null source cannot be resolved to a loaded extension package (after checking global mode). For feedback, this ambiguity should be treated as an unresolved policy result and fail closed, without changing the existing Mihon `GetIncognitoState` behavior. A separate feedback policy adapter may distinguish known built-in sources from unknown/unloaded extension sources; that classification still needs source-manager inspection and tests.
- The feedback adapter waits for ExtensionManager's initial load before entering its lifecycle lease. Once inside, it holds the lifecycle mutex while acquiring the Incognito coordinator and completing the SQL transaction. The preference coordinator alone cannot lock extension lifecycle; the separate lease is required.
- Strict serialization gives a clear ordering: if a feedback transaction acquires the coordinator first, it completes before the Incognito toggle takes effect; if the toggle acquires it first, the feedback operation observes the new active state and is rejected. This is linearizable ordering, not retroactive cancellation of an already committed write.

Thus strict serialization is feasible without changing existing Mihon user-visible behavior, provided all known preference writers and restore paths are routed through the shared coordinator and unresolved extension identity is handled separately. Do not claim full strict privacy until that latter policy and all future mutation call sites are covered.

### 18.5 Required tests before schema implementation

**Coordinator ordering**
- Feedback acquires coordinator first: feedback commits, then Incognito toggle writes; result is ordered before activation.
- Incognito toggle acquires first: feedback waits, then sees active Incognito and performs no SQL write.
- Two concurrent per-extension toggles for different packages both survive (no lost set update).
- Global reset and backup restore serialize against feedback writes.
- App restore of `incognito_extensions` cannot race a feedback write; global `incognito_mode` is excluded from the current backup format.

**Preserved Mihon behavior**
- MainActivity relaunch still resets global Incognito to false.
- Turning global Incognito off still triggers existing source-route pop and ReaderActivity finish behavior.
- Turning per-extension Incognito off retains current route/Reader behavior; this feature must not introduce new navigation or force-close behavior.
- MainActivity banner and BrowseSourceViewModel last-used-source guard still react to the same effective Incognito state.
- Keyboard no-personalized-learning flag still follows global Incognito.

**Policy/source lifecycle**
- Global active blocks feedback regardless of source.
- Known extension with package in per-extension set blocks.
- Known non-Incognito extension allows when global is off.
- Unknown/unloaded extension is not silently treated as non-Incognito for feedback.
- Extension unload/reload while a feedback write is starting cannot produce an allow decision from an ambiguous mapping.

**Database**
- Coordinator remains held until the SQL transaction commits or rolls back.
- Cancellation releases the coordinator and rolls back the SQL transaction.
- Preference write failure prevents the corresponding mutation from being reported successful.

No coordinator, source-policy adapter, tests, preference API changes, SQLDelight schema, migration, or application code were implemented in this audit.


## 19. Source identity resolution for feedback Incognito policy

Follow-up to §18. The source-manager path was inspected to distinguish a legitimate non-extension source from an extension source that is currently unavailable.

### 19.1 Verified source-manager behavior

- `SourceManager` exposes `get(sourceKey)`, `getOrStub(sourceKey)`, `getAll()`, and `getStubSources()`.
- `AndroidSourceManager.sourcesMapFlow` is populated from the loaded extension map plus exactly one built-in source: `LocalSource.ID to localSource`.
- `get(sourceKey)` reads the currently loaded source map and returns null when the ID is not currently active.
- `getOrStub(sourceKey)` returns a persisted/available `StubSource` for an inactive extension source, or creates a blank stub when no metadata is available.
- StubSource contains source ID, language, and display name, but no extension package name.
- `ExtensionManager.getExtensionPackage(sourceId)` resolves package name only from currently loaded extensions; it returns null when the source is not in a loaded extension.

Therefore, in this application implementation, LocalSource is the only known built-in source in AndroidSourceManager. Other currently active sources are supplied by loaded extensions. A non-local source that cannot be resolved is not proof of a non-Incognito source; it may be an unloaded extension whose package name cannot be recovered from StubSource.

### 19.2 Feedback-only policy classification

Do not change `GetIncognitoState` because that would alter Mihon behavior. A separate feedback policy can classify:

1. `sourceId == null`: unknown identity; reject feedback persistence.
2. `sourceId == LocalSource.ID`: known local source; apply global Incognito only.
3. Active non-local source with a resolvable extension package: apply global Incognito OR package membership in `incognito_extensions`.
4. Non-local source absent from the active source map or without a resolvable package: unresolved; fail closed and do not write feedback.

This preserves feedback capability for local manga while preventing an unloaded extension from being silently treated as non-Incognito. Do not use a StubSource's display name or language to infer package identity.

### 19.3 Extension lifecycle and snapshot ordering

The extension loaded map is updated atomically as a StateFlow map by ExtensionManager, and AndroidSourceManager rebuilds its source map from the loaded extension list. These changes are not governed by the Incognito preference coordinator.

The feedback policy must hold an extension source-identity lease across the preference/database critical section. ExtensionManager already serializes load, unload, and registration/remapping through its private lifecycle mutex; the feedback adapter uses a scoped callback that holds that same mutex while it evaluates Incognito and completes the SQL transaction. The lock order is extension lifecycle lease → shared Incognito preference coordinator → SQL transaction. Extension lifecycle code does not acquire the preference coordinator, so this order introduces no reverse-lock cycle.

The lease waits for initial extension loading before taking the lifecycle mutex. It resolves the source ID against the loaded extension map while holding that mutex and fails closed if zero or multiple distinct packages claim the ID. The callback remains inside the lease until the feedback transaction commits or rolls back, so an unload or source-ID remapping cannot interleave with the write. LocalSource remains independent of extension lifecycle and is governed by global Incognito only.

### 19.4 Updated feasibility conclusion

Strict serialization is feasible without changing existing Mihon UI/Reader/navigation behavior when the two independent mutation domains are ordered explicitly:

- The ExtensionManager lifecycle lease serializes source-ID/package mapping against extension load, unload, and remapping.
- The shared Incognito preference coordinator serializes global/per-extension preference writes and app preference restore against feedback persistence.
- Feedback writes acquire these in the fixed order: extension lifecycle lease → Incognito preference coordinator → SQL transaction.
- Unknown, unloaded, or ambiguously mapped non-local sources fail closed; LocalSource is governed by global Incognito only.

The global/per-extension preference values and existing Mihon semantics remain unchanged. The lease protects an in-flight feedback write; it does not create cross-source identity or automatically rebind old feedback after a source ID changes.

### 19.5 Additional tests

- LocalSource is recognized as a known non-extension source and is blocked only by global Incognito.
- Active extension resolves package identity and honors per-extension preference.
- Unloaded extension represented by StubSource is unresolved and feedback write is rejected.
- Extension unload/remapping waits until an in-flight feedback write releases the lifecycle lease.
- Multiple loaded packages claiming the same source ID are ambiguous and fail closed.


## 20. Incognito coordination implementation checkpoint — 2026-12-27

**Status:** The shared preference-write coordinator and feedback-only source policy were implemented, validated, and merged to `main` in PR #10 (merge commit `fd3bd9c13ce876ad71198b68ff0b5631da303d94`). The checkpoint below records the implementation that now forms the persistence boundary for the next feature slice.

### 20.1 Shared coordinator

- Added `domain/.../IncognitoWriteCoordinator.kt` as an app-scoped singleton in the domain module, available to app and future data-layer feedback persistence.
- The coordinator uses a coroutine `Mutex` and a suspending critical-section block. It releases the mutex in `finally`, including on cancellation or exceptions.
- The lock can span a suspending SQLDelight transaction; the critical-section API is deliberately suspending.

### 20.2 Known Incognito writers routed through the coordinator

1. **Global More switch:** `MoreViewModel` no longer exposes the direct `PreferenceMutableState` setter for Incognito. Its getter remains backed by the same observed state; its setter launches a coordinator-protected preference write in `viewModelScope`.
2. **Global relaunch reset:** `MainActivity` keeps the same reset point and value (`false`), now protected by the shared coordinator.
3. **Per-extension switch:** `ToggleIncognito.await` is now suspending and performs its read-modify-write under the coordinator. `ExtensionDetailsViewModel` launches it from `viewModelScope`; the existing preference Flow continues to update the switch.
4. **App preference restore:** `PreferenceRestorer.restoreApp` routes the full app-preference restoration through the same coordinator. Source-specific extension preferences remain on their separate SharedPreferences path.

The read-only Mihon consumers, Reader snapshot/lifecycle, route-pop behavior, banner, BrowseSourceViewModel guard, and keyboard flags are unchanged.

### 20.3 Backup compatibility correction

The earlier audit statement that both Incognito keys were backed up was incorrect. Source inspection confirms:
- Global `incognito_mode` is created with `Preference.appStateKey` and excluded by `PreferenceBackupCreator.createApp`.
- Per-extension `incognito_extensions` is an ordinary preference and can be restored.
- The new backup compatibility test locks this behavior in. No backup model or serialized representation was changed.

### 20.4 Feedback-only policy adapter

- Added the domain-facing `HomeFeedbackIncognitoPolicy` contract and `HomeFeedbackSourceIdentity`.
- Added an app-scoped implementation that resolves `LocalSource.ID` as Local, captures the loaded extension package for active extension sources, and returns Unknown for null/unresolved/unloaded non-local sources.
- Unknown is always Incognito for feedback (fail closed).
- Global Incognito blocks every identity. Local source is otherwise allowed. Extension source is blocked when its captured package belongs to `incognito_extensions`.
- This adapter does not modify Mihon's existing `GetIncognitoState` behavior.
- Resolve source identity before acquiring the coordinator. Evaluate preferences only inside the coordinator, then retain the coordinator through the future feedback SQL commit/rollback.
- Extension install/unload/remapping is serialized for the duration of each feedback write through an ExtensionManager lifecycle lease. The lease and Incognito coordinator use the fixed order: lifecycle lease → preference coordinator → SQL transaction. Ambiguous source-ID ownership fails closed.

### 20.5 Tests added

- Domain coordinator ordering tests cover feedback-first and Incognito-first serialization.
- App policy tests cover unknown/unloaded fail-closed, LocalSource global-only behavior, active extension membership, and global override.
- Restore coordination test verifies that app preference restore waits for the shared lock before mutating `incognito_extensions`.
- Backup compatibility test verifies that global app-state Incognito stays excluded while the extension set remains backed up.

These tests are added but their execution result must be reported separately from their existence. No SQL transaction exists yet to test coordinator retention through feedback commit/rollback; that integration test belongs with the future repository implementation.


### 20.6 CI validation result

- Build & Test run [#52089208967](https://github.com/beyonderbliss/yomira/actions/runs/52089208967) on commit `bf8f78a70700a23d19565ed6b18299dbb800ead9`: **success**.
- Spotless: **passed**.
- Unit tests: **passed**, including the new coordinator ordering, policy, restore, and backup compatibility tests.
- SQLDelight migration verification: **passed**.
- No feedback schema or migration was introduced. A future repository-level test must still prove that the coordinator remains held until a real SQL transaction commits or rolls back.


## 21. Source Health relationship and non-coupling

Source Health is an operational diagnostic system, not a taste or preference model.

- Its assessments are scoped to a source, operation, and observed network context. They describe evidence about the operation, not the user's opinion of the manga or extension.
- Source Health status, confidence, failure class, network context, and observation frequency must not become positive/negative preference signals, popularity signals, or ranking weights.
- Current Home sections and the first local personalization foundation remain usable without Source Health data. No Source Health runtime dependency, evaluator call, network probe, extension request, VPN action, or automatic source migration is part of this contract.
- If a future discovery feature uses Source Health, it may do so only as optional, fresh, operation-relevant availability context or eligibility information. Missing/stale assessments remain unknown and must not be interpreted as healthy or globally unavailable.
- Source Health events must never be used to reconstruct reading behavior or Incognito activity, and health assessments must not be transferred across source entries as if they established manga identity.
- The current Source Health runtime consumer is the Extension Details surface. That integration does not imply Home recommendation integration.

The Incognito write coordinator, feedback-only source policy, and Home feedback repository are separate from Source Health. They serialize known Incognito preference writes with feedback transactions and fail closed for unresolved feedback source identities. They do not change Mihon's existing `GetIncognitoState`, Reader lifecycle, route, banner, or keyboard behavior. Source Health diagnostics remain excluded from personalization evidence; Incognito is not currently a zero-diagnostic-trace mode.

See [Yomira Source Health Contract](source-health-contract.md) for the diagnostic evidence model and its operational boundaries.


### 21.1 Diagnostic events are not personalization evidence

The current Source Health observation call sites may persist sanitized operational events while Incognito is active. These events are not reading history or taste signals and are excluded from the Home Personalization profile by contract. The existing Mihon Incognito guards for progress, history, and tracker updates remain unchanged. This does mean Incognito is not currently a zero-diagnostic-trace mode; suppressing Source Health events during Incognito would require a separate explicit privacy decision and dedicated tests.


## 22. Home feedback persistence implementation checkpoint — 2026-12-27

**Working branch:** `feature/home-feedback-persistence`, based on merged `main` commit `fd3bd9c13ce876ad71198b68ff0b5631da303d94`.

### 22.1 Selected additive schema

- Option A from §16.2 is selected for implementation review: one independent `home_feedback` table, opaque UUID primary ID, exact `(source_id, remote_url)` unique binding, no manga foreign key, and one row for the three independent feedback dimensions.
- Current merged schema head is migration 23; this feature adds migration 24 without rebuilding Mihon tables.
- `rebound_at_epoch_ms` records an explicitly confirmed rebind. The repository implementation requires an orphaned old record, a present and unoccupied target pair, stale-selection checks, and Incognito policy checks for both identities; it preserves the feedback UUID and all three state dimensions. No automatic matching or rebind is allowed.
- Existing favorites, read history, progress, categories, tracker values, and bookmarks are not backfilled into feedback.

### 22.2 Repository boundary

- All create/update actions enter a scoped source-identity lease before acquiring the shared coordinator.
- Unknown, unloaded, or ambiguously mapped non-local sources fail closed through the feedback-only policy.
- The lease uses ExtensionManager's existing lifecycle mutex and remains held through preference evaluation and the complete SQL transaction, preventing extension load/unload/remapping from interleaving with a feedback write.
- Lock order is lifecycle lease → shared Incognito coordinator → SQL transaction; extension lifecycle code does not acquire the Incognito coordinator.
- A feedback row can be created only if the exact manga source-entry pair exists inside the transaction.
- Source kind and extension package name are captured at creation for later policy evaluation; the package name is not part of the source-entry identity key.
- The local manga row ID is derived at read time and is never persisted as feedback identity.
- Manga deletion leaves feedback intact; exact-pair LEFT JOIN classifies it as orphaned.
- Repeated active selections are idempotent; the three state dimensions update independently.

### 22.3 First implementation scope

The repository slice contains local reads and the three state mutations: preference stance, Already read, and Hidden. It also exposes explicit orphan-only deletion, separately confirmed Clear All, and a user-confirmed transactional rebind. Deletion and Clear All serialize with feedback writes but remain available during Incognito because they do not create preference evidence. Rebind preserves the feedback ID and dimensions, checks both old and target Incognito identities, requires an attached target manga row, rejects occupied targets, and updates the exact pair atomically. No UI, ranking, profile aggregation, automatic signals, or export/import is included yet.

### 22.4 Validation required

- SQLDelight generation and migration verification for migration 24.
- Real in-memory SQLite repository tests using the existing JDBC driver/test database factory.
- Exact-pair identity, one-row uniqueness, state independence, idempotency, Incognito rejection, source-entry absence, and orphan retention.
- Real SQLite transaction rollback and shared-coordinator ordering tests are included; CI must verify them on the exact PR head.



## 23. PR #11 implementation review — 2026-12-27

**Final reviewed code head:** `f269ce88eeebe2829cd1f1a34e7a2efd4208bbf4`  
**Validation:** Build & Test run #98 — PASS on the exact final reviewed code head (`spotlessCheck`, `testDebugUnitTest`, `verifySqlDelightMigration`). Earlier runs #73 and #97 are historical checkpoints; #93, #95, and #96 failed and were corrected, while #94 was cancelled.  
**Review outcome:** No blocking defect found in the reviewed persistence path. PR #11 remains a draft pending product-owner merge authorization.

### 23.1 Verified implementation properties

- Migration 24 is additive and creates a Yomira-owned table without a foreign key to Mihon's manga rows.
- The unique exact-pair constraint is `(source_id, remote_url)`; current attachment is derived by LEFT JOIN and does not persist a local manga ID.
- Preference stance, Already read, and Hidden are independently mutable; repeated selections are idempotent.
- The repository checks the exact manga pair inside the transaction before creating feedback.
- The Incognito coordinator remains held through the suspending SQL transaction.
- Extension package identity is held stable through the ExtensionManager lifecycle mutex; the lock order is lifecycle lease → Incognito coordinator → SQL transaction.
- Unresolved or ambiguous extension identity fails closed. The existing Mihon Incognito behavior is not changed.
- Real in-memory SQLite tests cover exact identity, independent dimensions including resetting preference to Neutral without changing Already read/Hidden, idempotency, Incognito ordering, orphan retention/deletion, confirmed rebind/Clear All, and transaction rollback.

### 23.2 Review limitations retained for follow-up

- The current tests exercise the policy adapter and repository ordering, but do not directly stress ExtensionManager's real load/unload listener against an in-flight lease. Add a focused lifecycle concurrency test if ExtensionManager test seams can be introduced without broad production refactoring.
- Explicit orphan-only deletion, confirmed Clear All, and user-confirmed transactional rebind are implemented at the repository boundary. The feedback record stores source kind and the extension package snapshot so the old identity can still be checked after the extension unloads. Tests cover confirmation, stale selection, missing/occupied target, old/target Incognito checks, and state preservation. No automatic orphan cleanup or identity migration is allowed.
- No UI, APK build, or Android device test is included in this PR.

### 23.3 Next implementation slice

The repository-level feedback lifecycle is complete: explicit orphan deletion, separately confirmed Clear All Home Feedback, and user-confirmed transactional rebind are implemented and covered by repository tests. The next slice after the feedback lifecycle was the read-only local preference profile from approved feedback and curated-interest inputs. That slice is implemented in `feature/home-intelligence-v01`; its exact scope and remaining boundaries are recorded in §24.


### 23.4 Completed feedback lifecycle follow-up

The persistence branch now also includes:

- `source_kind` and nullable `source_package_name` on the feedback record. Local entries store kind `local` and no package; extension entries store kind `extension` and the exact package name captured under the ExtensionManager lifecycle lease. This is policy context, not an identity-matching shortcut.
- Explicit orphan deletion guarded by feedback ID, expected old pair, and a transactional orphan check.
- Explicit Clear All guarded by a confirmation argument. It remains usable during Incognito because it deletes user data rather than creating preference evidence; it still serializes with other feedback mutations.
- Explicit rebind guarded by confirmation, stale old-pair detection, orphan status, target existence, target uniqueness, and both old/target Incognito policy checks. The source package snapshot allows the old policy to be evaluated even if its extension is no longer loaded.
- Rebind preserves the feedback UUID and all three feedback dimensions, and updates source binding plus rebind timestamp in one SQL transaction.

This completes the repository-level feedback lifecycle. The user-facing management UI remains a separate concern; the local preference profile implementation is documented in §24.


## 24. Local Home intelligence foundation v0.1 — implementation checkpoint

**Working branch:** `feature/home-intelligence-v01`, based on the post-PR #13 `main` head `d81e2a8eeed106c482bc6e6d513fbd9d238c1d9b`.

### 24.1 Implemented domain projection

- `HomePreferenceProfileBuilder` builds a deterministic, in-memory projection from `MangaRepository.getFavorites()` and `HomeFeedbackRepository.getAll()`.
- The projection keeps explicit preference evidence separate from curated library entries and source-provided descriptors.
- Descriptors retain their evidence source-entry list. Genre, author, and artist values are trimmed and grouped case-insensitively for descriptor comparison; source-entry identity itself remains exact and is never URL-normalized.
- Orphaned explicit feedback remains attached to its exact source-entry identity. It is not rebound to a different entry or silently discarded.
- Neutral feedback is not treated as an explicit preference. Not interested and Hidden remain separate exclusion reasons. Already read remains an independent eligibility correction.
- Coverage is classified as Empty, Partial, or Usable. No persisted profile table or duplicate source of truth is introduced.

### 24.2 Candidate eligibility

- `HomeCandidatePolicy` applies hard exclusions before any future ranking.
- Hidden and Not interested exclude the exact candidate on every recommendation surface.
- Already read and existing library membership exclude candidates from Unread Discovery, but do not automatically exclude them from a Contextual surface. Library membership is checked against both the candidate snapshot and the profile's exact `(source_id, remote_url)` curated-entry identities, so a stale candidate favorite flag cannot bypass the exclusion.
- More like this is retained as positive evidence; it does not override Hidden or Not interested.
- The policy returns eligibility and explicit exclusion reasons only. It does not rank or score candidates.

### 24.3 Evidence explanations

- `HomeRecommendationExplainer` can explain an exact More like this action, an existing library entry (using the profile's exact source-entry identity as well as the candidate snapshot), or an exact source-attributed genre/author/artist descriptor shared with curated entries.
- Descriptor explanations retain the exact source entries that supplied the evidence.
- No title-only matching, cross-source work identity inference, popularity signal, or numeric relevance score is introduced.
- Missing evidence produces no manufactured explanation.

### 24.4 Boundaries deliberately retained

- The profile reads favorites and feedback only. It does not read progress, completion, history, bookmarks, duration, categories, notes, or tracker scores.
- The profile is computed on demand; there is no cache, migration, profile persistence, network request, external metadata provider, or AI call.
- This domain slice is not yet wired into Home UI and does not change existing Home shelves.
- Ranking, candidate retrieval, tie-breaking, diversity, freshness, exploration policy, and recommendation validation remain separate decisions.
- Existing Home and Reader behavior must remain usable if profile retrieval is empty or unavailable.

### 24.5 Validation

The new domain tests cover signal separation, descriptor provenance, orphan retention, Neutral handling, Empty/Partial/Usable coverage, combined hard exclusions, surface-specific Already read/library behavior (including stale candidate snapshots), exact metadata explanation, and explicit positive explanation without metadata. Build & Test run #114 on exact PR head `af673fdcfb0183cfb72f4aedb1a87921d660bbc3` passed code formatting, unit tests, and SQLDelight migration verification.
