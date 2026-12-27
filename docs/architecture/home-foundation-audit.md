# Home Foundation — Repository Audit

**Status:** Initial Home foundation merged into `main`; core Android device smoke test passed (user-reported, 2026-12-26)  
**Implementation branch:** `feature/home-experience-foundation`  
**Baseline commit:** `741e26ab327ca1b3e5462d1292a48ba2e00446b5` (`main` at audit start)  
**Audit scope:** Existing Home shell, top-level navigation, library/history/update data paths, and boundaries for the first Home implementation.  
**Evidence:** Baseline source inspection, post-merge GitHub state, Run #18 CI results, and the product owner's direct Android smoke-test report recorded in §11.

## 1. Executive finding

Yomira already has a `HomeScreen` entry point, but it currently acts as the top-level navigation shell. It opens the Library tab by default. There is no dedicated personalized Home content tab or Home-specific ViewModel in the inspected baseline.

This means the first Home milestone is not a new application shell. It is a new product surface integrated into the existing Navigation 3 and Material Navigation Suite structure.

## 2. Verified current structure

### 2.1 App entry and navigation

- `mihon/core/navigation/AppNavGraph.kt` registers `HomeRoute` and renders `HomeScreen()`.
- `eu/kanade/tachiyomi/ui/home/HomeScreen.kt` owns `TopLevelRoute`, the tab navigator, adaptive bottom navigation/rail, and tab event routing.
- The initial tab is currently `TopLevelRoute.Library`.
- The current visible tabs are Library, Updates, History, Browse, and More.
- The Home shell uses Navigation 3, `NavigationSuiteScaffold`, saveable tab state, and the existing predictive-back decorator.
- `TabEvent` is already used to route cross-tab actions. Existing deep links and navigation events must remain compatible.

### 2.2 Existing data surfaces

- Library content is provided by `LibraryTab` and `LibraryViewModel`.
- The Library ViewModel already composes favorite manga, categories, filters, and related library state. It also has a next-unread-chapter path used by the existing Continue Reading action.
- Reading history is provided by `HistoryTab` and `HistoryViewModel`, backed by `GetHistory` and `GetNextChapters`.
- Updates are provided by `UpdatesTab` and `UpdatesViewModel`, backed by the existing `GetUpdates` flow and Mihon's update pipeline.
- Manga detail navigation uses `MangaRoute`; chapter reading is launched through the existing `ReaderActivity` intent path.
- Existing cover loading and presentation components should be reused where their contracts fit. Home must not introduce a parallel cover downloader/cache.

## 3. Product constraints carried into implementation

The Home plan and Source Health contract are planning/architecture documents, not proof that all described capabilities exist at runtime.

The first implementation must preserve these boundaries:

1. Render useful local state without waiting for network access.
2. Keep Home data access read-only with respect to Mihon-owned reading/library state unless a user explicitly performs an existing action.
3. Do not infer that a title is liked merely because it was opened or read.
4. Exclude incognito activity from personalization.
5. Do not equate metadata presence with a verified reading source.
6. Do not make recommendations depend on Source Health runtime APIs until the relevant branch work is integrated and the actual interface is verified.
7. Keep reader page loading and the reader's own next-page prefetch outside Home scheduling.
8. Any Home-owned prefetch must be bounded, cancellable, and deferred while reading or when resource pressure warrants it.
9. Do not replace Mihon's existing update, library, history, extension, reader, or image-cache pipelines merely to populate Home.

## 4. Navigation question

The product plan proposes five primary destinations: Home, Library, Updates, Browse, and More. The current Mihon-derived shell has five destinations but uses History in place of Home.

The product decision is now settled: the five primary destinations are Home, Library, Updates, Browse, and More. History is removed from primary navigation and opened from a dedicated entry in More. The existing History screen and its behavior remain intact; the richer personal reading timeline idea is deferred.

The implementation uses an app-level History route so opening History from More preserves a normal Back path to More. Legacy History tab selections are redirected to Home, and legacy TabEvent.History events open the new History route.

## 5. First implementation boundary

Recommended first vertical slice:

- Add a dedicated Home destination and make it the initial destination.
- Keep exactly five primary destinations: Home, Library, Updates, Browse, and More.
- Move the existing History screen to a dedicated route opened from More; preserve its existing behavior and Back navigation.
- Defer any richer History timeline or analytics experience.
- Start with local, already-available data: Continue Reading, recent reading context, and existing update summaries where they can be reused safely.
- Use existing Manga and Chapter navigation routes.
- Provide independent loading/empty/error states for Home sections.
- Do not introduce external metadata providers, recommendation ranking, Source Health integration, VPN automation, or new remote networking in this first slice.

The initial Home slice should prove the screen architecture and data boundaries before introducing personalization or discovery providers.

## 6. Files inspected

- `app/src/main/java/eu/kanade/tachiyomi/ui/home/HomeScreen.kt`
- `app/src/main/java/mihon/core/navigation/AppNavGraph.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/library/LibraryViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/history/HistoryTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/history/HistoryViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/updates/UpdatesTab.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/updates/UpdatesViewModel.kt`
- `app/src/main/java/eu/kanade/tachiyomi/ui/more/MoreTab.kt`
- `app/src/main/java/eu/kanade/presentation/more/MoreScreen.kt`

## 7. Not yet verified

- Recomposition cost and performance under sustained Home/background activity.
- Build and test status for this branch.
- Whether the Home plan's proposed section ordering is the final UX.
- Exact reusable APIs and efficient query shapes for a Home-specific read model.
- Any universal priority guarantee across extension-owned HTTP clients; the current product plan explicitly requires an implementation audit before making such a claim.

---

This audit records the baseline and safe implementation boundary. The current Home UI is an initial local Continue Reading foundation; recommendation logic and resource scheduling have not been implemented.


## 8. Initial implementation checkpoint (pre-merge)

The first navigation and Home foundation change is committed on this branch:

- The initial destination is Home.
- The primary navigation contains Home, Library, Updates, Browse, and More.
- History is opened from More through an app-level route; its existing screen and ViewModel are reused.
- A legacy saved History tab selection is redirected to Home, and the existing History tab event is routed to the new History destination.
- The first Home content slice reads the latest reading context through the existing `GetNextChapters` and `GetManga` domain interactors and offers a direct Continue action through the existing `ReaderActivity` path. It refreshes this local reading context when the app returns to the foreground.
- No metadata provider, recommendation engine, Source Health runtime integration, VPN automation, or new network request is introduced.

**Validation status:** navigation, the first local Continue Reading surface, and documentation changes are committed. Source was inspected after editing, but no Android build or runtime test has been run in this environment; device behavior remains to be validated.

## 9. Public validation and private signed-build boundary

The public repository's GitHub Actions workflow is for source validation and tests only:

- Code-format verification through `spotlessCheck`.
- Unit tests through `testDebugUnitTest`.
- SQLDelight migration verification through `verifySqlDelightMigration`.
- Test reports may be uploaded when unit tests fail, to support diagnosis.

The public validation workflow must not assemble or publish APK artifacts and must not consume signing-key secrets. Signed APK production, including access to the persistent signing key, belongs in the separate private build repository. The private repository and its signing workflow are intentionally outside this public repository's trust boundary.

The existing release workflow remains guarded by an upstream-repository condition and is not the Yomira private signing pipeline.

**Workflow change:** `.github/workflows/build.yml` was adjusted on this branch to remove the release APK build and APK/mapping artifact uploads. This policy change is source-inspected; GitHub Actions has not yet run against this branch.

### CI investigation update

- The first PR validation attempt failed before action setup because the pinned `actions/setup-java` SHA could not be resolved. The workflow now uses the official `v6.3.0` release ref; the subsequent run successfully resolved and downloaded the action.
- The next run checked out the PR merge commit successfully, then stopped at `actions/dependency-review-action` with GitHub API `403 Forbidden` on the dependency-review endpoint. JDK setup, Gradle setup, formatting, unit tests, and SQLDelight migration verification were skipped.
- Because this public fork's dependency-review endpoint is not currently accessible, the Dependency Review step was removed from this validation workflow. This does not disable compilation/tests; it removes only the unavailable API-dependent check. Reconsider it if repository dependency-graph permissions/settings are later made available.
- The first Gradle validation run reached `spotlessCheck` but failed on Kotlin import grouping in `HomeScreen.kt`; unit tests and SQLDelight verification were skipped because the workflow stops at the first failed step.
- The formatter diff showed that the `mihon.app.di`, `mihon.core.navigation`, and `mihon.icons` imports must be grouped in that order, with `HistoryRoute` in the navigation group. This was corrected in commit `901f1b0`; a new PR validation run is pending.
- The subsequent CI run passed `spotlessCheck` and reached `testDebugUnitTest`, where Kotlin compilation failed because the `MaterialSymbols` and `Book` imports used by the Home tab icon had been accidentally removed while correcting import order. Restoring those imports is the next fix; SQLDelight verification has not yet run.


### Run #14 — formatter evidence and correction

- Run #14 checked out PR merge commit `f7eb3a641ad98ebb8404fce5baae5edb9b5ba40b`, which includes branch head `0bb20a8c11f1853c0120916cbd3c86b4a5c8748e`.
- JDK and Gradle setup succeeded. The run failed only at `:app:spotlessKotlinCheck`; unit tests and SQLDelight verification did not execute.
- The formatter's exact diff showed that `MaterialSymbols` and `Book` were present but placed before the remaining `mihon.core.navigation.*` imports. Spotless requires the complete navigation import group first, followed by `mihon.icons.*`.
- Corrected `HomeScreen.kt` by moving those two icon imports after `rememberPredictiveBackNavEntryDecorator`, preserving both required symbols and matching the formatter's reported order.
- This correction is source-inspected only at this point. A fresh CI run must confirm `spotlessCheck`; compilation, unit tests, and SQLDelight remain unverified.


### Final review update — Run #15 and documentation reconciliation

- Run #15 (commit `5e7e3bc3b5a0bbcf6d0f8eb26ddd0ba3e921b337`) completed successfully: `spotlessCheck`, `testDebugUnitTest`, and `verifySqlDelightMigration` all passed. The test-report upload was correctly skipped because unit tests did not fail.
- The run validates source formatting, compilation/unit-test execution, and SQLDelight migration verification. It does not constitute an Android device/runtime UI test.
- Final diff review found that the copied `source-health-contract.md` described Evaluator v1 as implemented, while the Home PR does not include evaluator code and the inspected Source Health branch contains the observation foundation rather than an evaluator implementation. The contract was corrected to distinguish the observation foundation on `feature/source-health-p0-1-event-foundation` from the still-specified, not-yet-implemented evaluator behavior. This avoids treating a contract as proof of runtime implementation.
- The Home PR remains open and unmerged. A new CI run is required for this documentation-only correction before the PR can be considered fully validated.


### Final review — workflow action pinning

- The PR validation workflow initially used the mutable `actions/setup-java@v6.3.0` release tag after an earlier resolver failure.
- Verified the official `v6.3.0` tag currently resolves to commit `d1374f8ac74474200d16ef8ecee22c7ae7a51880` in the upstream `actions/setup-java` repository, then pinned the workflow to that exact commit to match the repository's immutable-action reference policy.
- This is a CI supply-chain hardening change only; a fresh workflow run must validate the pinned reference before merge.


## 10. Post-merge checkpoint — 2026-12-25

The initial Home foundation has been integrated into the public repository's `main` branch.

- Pull request: [#1 — Home foundation: navigation and local Continue Reading](https://github.com/beyonderbliss/yomira/pull/1).
- Merge method: Squash and merge.
- Merge commit: `2230e2b04b4974e870ce24a84f179ec432a0543b`.
- Merged source head: `8f70cb83d0297ab3e5b5a996dcc261a7f9d4f886`.
- GitHub Actions Run #18 completed successfully for that exact source head: `spotlessCheck`, `testDebugUnitTest`, and `verifySqlDelightMigration` all passed.
- The public workflow remains validation-only; it does not assemble or publish an APK and does not use the persistent APK signing key.
- The merge does not establish Android device/runtime correctness. Home/Continue Reading, History entry from More, and Back navigation still require a device smoke test using a privately signed build.

The feature branch remains present after squash merge. Other active branches are not automatically rebased or reset by this merge; inspect their current heads and coordinate before reconciling any diverged work.


## 11. Android device smoke test — 2026-12-26

**Status:** `verified` for the behaviors explicitly exercised; user-reported device validation.

Nyx installed the Yomira build and confirmed the following behavior on an Android device:

- Home opens and displays normally.
- History is available from More and opens successfully.
- The Continue Reading section is visible when there is reading progress.
- Selecting the Continue Reading item opens the reader at the last page previously accessed.

The last point confirms that the Home action preserves the existing reader/progress path in the tested scenario; it is not a new progress-restoration implementation owned by Home.

**Evidence boundary:**
- This is a direct manual test report from the product owner, not an inference from CI.
- The exact installed APK/source commit was not recorded in the report. Do not attribute this result to a specific commit or build artifact.
- The test covers the listed happy paths only. It does not establish offline behavior, slow-network behavior, performance budgets, every navigation/back-stack edge case, or all device configurations.
- GitHub Actions Run #18 remains separate source-validation evidence for the original Home PR source head; it is not the Android device test.

## 12. Continue Reading visual enhancement — merged

The Continue Reading cover enhancement was integrated into `main` through PR #3:

- PR: [#3 — Home: enrich Continue Reading with manga cover](https://github.com/beyonderbliss/yomira/pull/3).
- Squash merge commit: `f3c393c26d135ed3c8e11129a733536b22d1a1f7`.
- Source head: `6d9740abc3b94719f237b49ba112f0aa78cd7633`.
- GitHub Actions Run #26 completed successfully for that exact source head: `spotlessCheck`, `testDebugUnitTest`, and `verifySqlDelightMigration` passed.
- The Continue Reading card reuses `MangaCover.Book`, Coil, and `Manga.asMangaCover()`; its existing `GetNextChapters` / `GetManga` read path and `ReaderActivity` action remain unchanged.
- The earlier Android smoke test validates the existing resume behavior, not the newly added cover presentation. The cover presentation itself still needs device confirmation.

No metadata provider, recommendation engine, Source Health dependency, VPN behavior, Home-owned prefetch, or new network request was introduced by this visual enhancement.

## 13. Recently Read — feature branch

A compact local-first Recently Read section is implemented on `feature/home-recently-read`:

- Reuses the existing `HistoryWithRelations` model, mapper, and `historyView` data; no second history store or schema migration is introduced.
- Adds a dedicated `recentlyRead` SQLDelight query with a five-row limit, selecting the latest read chapter per manga and ordering by `readAt` descending. The existing full History query and History screen behavior are unchanged.
- Home displays at most four entries in a horizontal row and excludes the manga already shown in Continue Reading to avoid duplicating the same title.
- Selecting a cover opens the existing manga detail route. The section is hidden when there are no eligible entries.
- Adds the section label to base resources and Indonesian translation.

## 14. Home feature-batch validation cadence

Nyx's product decision for the current Home development phase is to validate related features as a coherent batch rather than requiring an APK build and Android device test after every small slice.

- Continue implementing compatible local-first Home sections in the current feature branch/PR where practical.
- Keep source review, contract checks, and CI validation proportionate to each change; a green CI run does not itself mean the feature batch is complete.
- Defer the consolidated APK build and Android device/end-to-end test until the agreed Home feature batch is ready.
- Before closing the batch, review the accumulated diff, run required CI checks, build through the private signed-build workflow, and perform one coherent Android smoke/regression pass.
- This cadence does not waive CI or source review, and does not authorize merging any PR without Nyx's explicit approval.

## 15. New in your library — PR #4 candidate

A compact **New in your library** section is implemented on `feature/home-recently-read`:

- Reuses the existing local `updatesView`, `UpdatesWithRelations` mapper, and repository/interactor path; it does not start an update scan or make network requests.
- Adds a bounded SQLDelight query selecting one latest update entry per manga within the last 30 days. It chooses the latest fetched entry using `dateFetch`, with a deterministic chapter-ID tie-breaker when fetch timestamps match. The 30-day eligibility window uses the chapter's source-provided `dateUpload`; this is distinct from when Yomira detected/fetched the update.
- The section includes both read and unread chapters. It represents recently published/recorded library updates, not an unread-only queue.
- Home displays the manga cover, title, and chapter name; tapping a cover opens the existing manga detail route.
- Manga already shown in Continue Reading or Recently Read is omitted from this section to reduce repetition. Because the SQL query is limited before this UI-level de-duplication, the rendered section can contain fewer than four entries.
- The section stays hidden when there are no eligible locally recorded updates.
- Adds base and Indonesian labels. The English label is **New in your library**; the Indonesian label is **Pembaruan di pustaka**.

**Validation:** PR #4 head `26106079f4d934e1e0afae58fe0d8b8d0cf428f5` passed GitHub Actions Run #37 (`spotlessCheck`, `testDebugUnitTest`, and `verifySqlDelightMigration` all succeeded). This is source/CI validation, not Android runtime validation. APK build and device testing remain deferred until the Home feature batch is complete.

## 16. PR #4 validation checkpoint — 2026-12-26

- PR: [#4 — Home: add local-first reading context sections](https://github.com/beyonderbliss/yomira/pull/4).
- Base: `main`; head branch: `feature/home-recently-read`.
- Validated head: `26106079f4d934e1e0afae58fe0d8b8d0cf428f5`.
- Run #37 completed successfully. Formatting, unit tests, and SQLDelight migration verification passed.
- PR #4 remains open and unmerged. A green run does not authorize merging.
- The current Home feature batch is not yet complete. The consolidated private APK build and Android smoke/regression test remain deferred until the batch is complete.

## 17. Next Home development direction

After PR #4 is reviewed and merged with Nyx's approval, move to the **personalization foundation**, not directly to a recommendation UI:

1. Audit the existing local data that can safely inform personalization: library/favorites, categories, reading progress/history, bookmarks, and explicit user feedback if available.
2. Separate explicit preference from weak behavioral inference. Reading a title is not proof of liking it; pausing or abandoning is not proof of disliking it.
3. Respect the product privacy boundary: incognito activity must not contribute to personalization.
4. Review the existing metadata and manga-identity plans before designing any profile or candidate model. A source-specific manga entry must not be silently treated as a globally unique work.
5. Define a small, explainable, local-first profile and ranking contract before implementing Picked for You or Because You Read.

Do not introduce a remote metadata provider, recommendation engine, Source Health runtime dependency, Trending/Hidden Gems, VPN automation, or Home-owned prefetch as part of this audit/design slice. Keep the reader and the existing local Home sections independent of recommendation availability.

## 18. Home personalization foundation audit — 2026-12-26

The initial local-data and privacy audit is recorded in [Home Personalization Foundation](home-personalization-contract.md) on `feature/home-personalization-foundation`.

Verified findings:
- Existing manga rows are source-specific, unique by `(source_id, remote_url)`; no Yomira-owned canonical cross-source identity table or mapping contract exists in the inspected schema.
- Local signals include favorites, categories, notes, chapter bookmarks, read state, last-page progress, history timestamps, and reading duration.
- The reader resolves global and source/extension-specific incognito state. Its normal progress, history, and automatic tracker-progress writes are guarded when incognito is active.
- Categories are user organization, not inherently sentiment. Bookmarks and reading activity are not proof of liking.
- Current Home sections consume existing local Mihon data and do not constitute a preference profile or recommendation engine.

Design status:
- A conservative local-first, read-only, explainable profile contract v0.1 is proposed.
- No profile schema, ranking weights, recommendation engine, metadata provider, or UI was implemented.
- Existing Home sections and the reader remain independent of personalization.
- Remaining checks include incognito transition edge cases, tracker score provenance, and focused tests for the reader privacy boundary.

The audit and contract are source-inspection evidence only. No application build, GitHub Actions run, or Android device test was required or triggered for this documentation-only change.

## 19. Incognito lifecycle and tracker score provenance — 2026-12-26

Further source inspection refined the initial audit:

- `GetIncognitoState` exposes both `await(sourceId)` and a reactive `subscribe(sourceId)` flow. The flow combines global incognito mode, per-extension incognito preferences, and extension-package state.
- `ReaderViewModel.init()` currently calls `await(manga.source)` once and stores the result in a plain Boolean. The inspected ReaderViewModel does not collect the reactive flow. If the relevant setting changes while the ViewModel remains alive, the cached privacy decision can become stale.
- The actual user-facing path for changing global/per-extension incognito while a reader session remains active has not yet been traced. This is a verified implementation limitation with an unverified UI/lifecycle exposure path, not a claim that a privacy leak has been reproduced.
- A future correction must also account for pending delayed progress writes: updating the Boolean alone may not cancel a write already scheduled before incognito was enabled.
- Existing tracker score UI permits a user-selected score, but tracker bind/refresh operations also copy score values from remote tracker records into local storage. The `manga_track.score` schema has no origin/provenance field. Therefore tracker score is mixed-origin and is excluded from the first personalization contract.
- No focused ReaderViewModel/incognito tests were found in the repository tree inspected at this baseline. This does not prove there are no broader tests elsewhere; it means the current repository search did not surface focused coverage.

The personalization contract was updated accordingly. No reader code was changed in this audit pass; the next safe step is to trace the incognito UI/lifecycle path and inspect the pending progress-write race before deciding on a narrowly scoped fix and tests.

### 19.1 ReaderActivity lifecycle cross-check

The ReaderActivity source adds an important qualification:
- It observes only the global `BasePreferences.incognitoMode` flow.
- When that global setting changes to disabled, the activity finishes.
- It does not finish when the global setting changes from disabled to enabled.
- It does not observe the per-extension incognito preference set.

Thus, the stale cached `ReaderViewModel.incognitoMode` concern is not merely theoretical at the state-model level, but this audit has not yet established a normal in-app route that changes either setting while the reader is still active. The correct status is **verified stale-state design limitation; active-session user path not yet established**.

The delayed progress path also needs careful treatment:
- `updateChapterProgress` may schedule a delayed save in `viewModelScope`.
- `saveChapterProgress` moves the pending chapter to `writeChapterProgress`.
- `writeChapterProgress` launches persistence work in the longer-lived app scope and serializes it with a mutex.
- A safe privacy correction must re-check the current incognito decision at the actual persistence boundary and handle pending/in-flight writes; changing only the cached Boolean or cancelling only the delay job would not fully close the race.

No code fix was applied in this audit pass because the exact preference-changing UI path and the desired behavior for a reader session when incognito is enabled mid-session still need confirmation from the complete lifecycle flow.


## 20. Incognito control-path audit — 2026-12-26

The follow-up source trace identifies two user-facing controls:

- The global Incognito switch is on the More screen and is wired by MainActivity to `BasePreferences.incognitoMode`.
- The extension-specific Incognito switch is on Extension Details and is wired through `ExtensionDetailsViewModel.toggleIncognito` to `ToggleIncognito` and `SourcePreferences.incognitoExtensions`.

`GetIncognitoState.subscribe(sourceId)` reacts to both preference sources and extension-package changes. However, ReaderViewModel still resolves the state once through `await(sourceId)` and caches it. ReaderActivity observes only the global preference and finishes when it becomes disabled; it does not observe global activation or extension-specific changes.

The controls are hosted in the main app navigation while Reader runs in a separate Activity. The ordinary single-window route for changing either control while the same ReaderViewModel remains alive was not established. Multi-window and other lifecycle overlaps were not tested. Therefore the finding is **verified stale cached-state limitation; active-session user exposure remains unverified**.

The progress write path confirms why a superficial fix would be unsafe: pending progress may be transferred from a ViewModel-scoped delay into app-scoped persistence under a mutex. History saving also launches app-scoped work. A future fix must define the privacy check at the actual persistence and completion-side-effect boundary; cancelling only the delay job or refreshing the cached Boolean is insufficient.

A recursive tree audit at baseline `f8633ea65a35dbe66a134c20c594d508bddc275c` found no ReaderViewModel/incognito-specific test file. This is not proof that no indirect coverage exists. Focused tests should be added with any eventual code correction.

**Decision:** no reader code was changed. Mid-session activation semantics and the required concurrency guarantee must be defined before selecting a fix. The personalization profile remains local/read-only and must not collect any independent reader activity events.


## 21. Personalization feedback and identity design — 2026-12-26

The Home Personalization Foundation contract now records two proposed v0.1 boundaries:

- **Explicit feedback semantics:** More like this is positive explicit evidence; Not interested applies to the specific work and must not become a broad genre/author dislike; Already read is an eligibility/status correction rather than a rating; Hide is reversible Home presentation suppression rather than a negative taste signal. Feedback remains separate from behavioral inference, attaches to a source-specific entry unless a confirmed work identity exists, and is not captured during Incognito.
- **Manga Identity:** source entries, Yomira work identities, and external metadata-provider identities are distinct. Only confirmed mappings may support cross-source taste aggregation, feedback propagation, deduplication, or claims that two extension entries represent the same work. Mapping provenance, evidence, confidence, status, user correction/unlink, and orphan handling are required design concerns.

These are proposed contracts, not implemented behavior or an approved schema. No numeric ranking weights, automatic merge threshold, provider choice, profile table, feedback table, or recommendation UI has been introduced.

The current safe sequence is to keep any first profile source-local, decide/approve the feedback semantics, then design the minimal local feedback lifecycle. Cross-source recommendation work remains deferred until identity mapping and correction behavior can be tested independently.


## 22. Local Preference Profile v0.1 design — 2026-12-26

The Home Personalization contract now proposes a local, derived evidence snapshot rather than a personality model or opaque taste score. The profile keeps explicit feedback, curated library interest, source-provided content descriptors, and behavioral observations separate.

For v0.1, only explicit feedback and curated library/favorite context may contribute. Source-provided genre/author/artist metadata remains attached to the exact source entry and is a descriptive hint, not proof of preference. Categories, free-text notes, tracker data, and all reading-behavior signals (bookmark, progress, read state, history, duration) are excluded from profile derivation until their semantics and Incognito write boundary are safe and tested. Existing Mihon/Home reading behavior is unchanged.

The profile is proposed as a computed domain projection, not a duplicated persistent aggregate. Mihon remains source of truth for library and reader data; Yomira will own explicit Home feedback. Feedback lifecycle, backup/export, source-entry deletion, Incognito action-boundary checks, and focused domain tests are implementation gates. No schema, migration, repository, ranking weights, UI, or application code has been added.

This is a proposed design, not an implemented capability. It intentionally allows a useful source-local foundation while deferring cross-source aggregation, behavioral learning, and numeric ranking.


## 23. Explicit feedback lifecycle design — 2026-12-26

The proposed feedback state model now separates three dimensions per exact source entry: a mutually exclusive preference stance (Neutral / More like this / Not interested), an independent Already read correction, and an independent Hidden presentation flag. Undo affects only the selected dimension; repeated actions are idempotent; timestamps record change order but do not create preference strength or decay.

The design also records that removing a title from the Library must not clear feedback, profile rebuild must not delete feedback, and source-entry cleanup cannot silently rely on a cascading foreign key. Retention of feedback after source-row cleanup remains an explicit unresolved design choice because Mihon's cleanup can remove non-library entries.

The first persistent-feedback implementation is proposed to remain local and survive normal app updates/migrations, but not silently join Mihon's existing backup format. Dedicated export/import is deferred and data-loss behavior after app-data removal/reinstall must be documented. Focused state-machine, Incognito action-boundary, candidate-eligibility, and storage-failure tests are required before shipping.

This is design only. No SQLDelight schema, migration, application code, or backup behavior has changed.


## 24. Manga cleanup and backup lifecycle audit — 2026-12-26

Source inspection now distinguishes three operations:

- **Remove from Library:** sets favoriteAt = null; it does not delete the manga row. Optional downloaded-file deletion is a separate operation.
- **Advanced → Clear Database:** deletes selected non-library manga rows by source. By default, rows with any read chapter or nonzero last-page progress are retained; disabling the option deletes all selected non-library rows. Manga deletion cascades to chapters, history, manga-category links, tracker rows, and excluded scanlators. Reset history rows are also deleted after cleanup.
- **Backup/restore:** backup includes favorites and, when enabled, non-library manga with at least one read chapter or nonzero last-page progress. Unread non-library source entries are omitted. Restore matches entries by (source_id, remote_url), inserts a new local row if missing, and merges existing local rows without deleting unrelated entries absent from the backup.

The backup model serializes source ID/URL, selected manga data, and optional chapter/history/tracker/category/settings data, but contains no Yomira feedback. Local manga database IDs are not serialized. Restore can assign a new local ID after cleanup; it matches existing rows by source ID and URL. Automatic backup rotation retains at most four matching backup files in its configured directory.

**Design consequence:** a feedback record with only a foreign key to local manga.id and ON DELETE CASCADE would be lost during Clear Database. The safer direction is a non-cascading source-entry-scoped record that survives source-row deletion and reconnects only after exact identity confirmation. The current Mihon pair (source_id, remote_url) is a restore lookup key, not a canonical work identity; URL/source changes and orphan management still need a product/technical decision before schema approval.

No app code, SQLDelight schema, migration, or backup format changed.


## 25. Source identity and feedback reconciliation audit — 2026-12-26

### 25.1 Verified implementation evidence

- `data/src/main/sqldelight/tachiyomi/data/manga.sq` defines `manga.id` as the local primary key and a unique constraint on `(source_id, remote_url)`.
- The same query file resolves an entry by `source_id` plus `remote_url`; it does not use title or local ID for this lookup.
- Mihon backup restore uses the same pair as the current source-entry lookup identity, while backup records do not serialize the local manga primary key. A restored entry may therefore receive a different local `manga.id`.
- `domain/src/main/java/tachiyomi/domain/manga/model/Manga.kt` exposes `id`, `source`, and `url` as distinct fields.
- `domain/src/main/java/tachiyomi/domain/source/model/Source.kt` exposes numeric `id`, name, language, and presentation fields; it does not include an extension package identifier.
- `data/src/main/java/tachiyomi/data/source/SourceRepositoryImpl.kt` maps `source.id` directly into the domain source model.
- `domain/src/main/java/tachiyomi/domain/manga/model/MangaUpdate.kt` exposes partial user/state fields but no source ID or remote URL field. This inspected update model is not a mechanism for changing a manga's source-entry identity.
- The inspected manga table's uniqueness constraint makes duplicate exact source-entry pairs invalid in the normal database state.

### 25.2 Source ID continuity limitation

The current domain source model does not expose an immutable extension-package identity that Yomira could use as a second automatic matching key.

The extension declaration documentation for the current ecosystem describes source IDs as generated from source name, language, and a version seed unless explicitly assigned. It also documents preserving an existing ID during renames when continuity is intended. See:
- https://github.com/keiyoushi/extensions-source/blob/main/docs/extension-module.md
- https://github.com/keiyoushi/extensions-source/blob/main/CONTRIBUTING.md

This is external extension-authoring behavior and must not be generalized into a guarantee that every installed extension preserves its ID. It confirms that numeric source ID continuity is not something Yomira can independently guarantee.

### 25.3 Bounded conclusion

**Verified:** `(source_id, remote_url)` is the exact source-entry lookup pair used by the inspected Mihon data/restore paths. `manga.id` is local and non-portable.

**Verified:** the inspected domain Source model does not provide an independent extension package identity.

**Not established:** a universal, immutable source identity across all extension renames, forks, source migrations, or URL restructures.

**Not established:** an automatic safe mapping from a changed source ID or URL to its former identity.

**Not established:** a current in-app workflow that can prove two source entries with changed keys are the same work.

Therefore, automatic feedback reconciliation must use only exact `(source_id, remote_url)` matching. A changed pair remains orphaned until an explicit user-confirmed rebind. No title/author/artist/cover/chapter similarity, tracker ID, source display name, or URL normalization is approved as an automatic fallback.

### 25.4 Design outcome

The formal proposal is recorded in `docs/architecture/home-personalization-contract.md` sections 14–15:

- Separate immutable Yomira feedback-record identity from source-entry identity.
- Use a Yomira-generated opaque record ID (UUID recommended) for record continuity.
- Use the exact `(source_id, remote_url)` pair under the `mihon-source-entry/v1` identity namespace for automatic attachment.
- Derive Attached / Orphaned / Source unavailable / Conflict states through exact lookup; do not require a cascading `manga.id` foreign key.
- Preserve orphaned feedback indefinitely unless the user explicitly rebinds or deletes it.
- Reattach automatically only when the exact pair returns, including after restore with a new local manga ID.
- Require explicit, atomic, collision-checked user confirmation to bind a record to a changed pair.
- Keep feedback out of Mihon's current backup format; dedicated Yomira export/import remains a separate future design.

This is a source/documentation audit and domain contract proposal only. No SQLDelight schema, migration, DAO, repository, UI, app code, or backup behavior was changed.


## 26. SQLDelight feedback storage options review — 2026-12-27

### 26.1 Verified repository baseline

- SQLDelight plugin/dependency version: 2.4.1.
- SQLite dialect: 3.38.
- Schema source directory: data/src/main/sqldelight/tachiyomi/data/.
- Sequential migration files currently end at 22.sqm.
- PR workflow .github/workflows/build.yml includes ./gradlew verifySqlDelightMigration.
- manga has local integer primary key and UNIQUE(source_id, remote_url).
- chapter, history, manga_track, manga_category, and excluded_scanlator contain local manga-ID relationships; several use ON DELETE CASCADE.
- Migrations 19 and 22 rebuild existing core tables and recreate views. An independent feedback table avoids adding another reason to rebuild those tables.

### 26.2 Options compared

The formal comparison is in docs/architecture/home-personalization-contract.md §16:

- Option A: one independent feedback table — smallest model that preserves stable feedback ID, source-entry identity, state dimensions, and orphan lifecycle.
- Option B: feedback row plus binding table — adds a join and transaction complexity without a current one-to-many binding requirement.
- Option C: current-state table plus append-only event log — useful only if audit history/undo/sync becomes a real product requirement.
- Option D: durable source identity plus nullable local manga FK — possible with SET NULL but duplicates a derivable pointer and introduces synchronization/coupling.
- Option E: source-entry pair as primary key — conflicts with stable feedback-record identity across rebind.

### 26.3 Bounded technical conclusion

**Preferred candidate, not final approval:** Option A, with a UUID feedback primary key, exact (source_id, remote_url) unique composite constraint, no FK to manga, and atomic in-place rebind.

The unique composite constraint doubles as the exact lookup index; a duplicate non-unique index is unnecessary. Keep the source-entry fields NOT NULL and enforce valid state values. Do not use a partial unique index for non-neutral records, because neutral records still reserve the source-entry identity.

No FK is safer than CASCADE, RESTRICT, or SET NULL for the first version. The source pair is the durable identity; attachment is derived by exact lookup. SET NULL remains a possible future optimization only if a local-row cache is justified by measured performance.

### 26.4 Migration and validation boundary

If the candidate is approved later, the likely migration is additive: new feedback .sq file plus the next sequential .sqm after the migration head rechecked at implementation time (currently 22, so 23 would be expected). No existing Mihon table/view/backup model should be changed for the initial feature.

Validation must include migration verification, state-machine tests, exact identity/orphan/rebind tests, collision/rollback tests, and Incognito persistence-boundary tests. No build, CI, or migration validation was run for this documentation review.

No schema, migration, DAO, repository, UI, or app code was changed.


## 27. SQLDelight transaction and Incognito boundary audit — 2026-12-27

### 27.1 Transaction API evidence

- SQLDelight 2.4.1, async generation enabled in data/build.gradle.kts.
- Version-pinned runtime source: https://raw.githubusercontent.com/sqldelight/sqldelight/2.4.1/runtime/src/commonMain/kotlin/app/cash/sqldelight/Transacter.kt
- Version-pinned transaction guide: https://raw.githubusercontent.com/sqldelight/sqldelight/2.4.1/docs/common/transactions.md
- Suspending transaction APIs support typed rollback, exception rollback, and afterCommit/afterRollback hooks.
- Existing usage in MangaRepositoryImpl, ChapterRepositoryImpl, and TrackRepositoryImpl demonstrates multi-query transactions and transactionWithResult. No custom transaction manager is needed.

### 27.2 Repository error-handling evidence

Existing repositories are inconsistent about exceptions: some propagate, some log and return false, and HistoryRepositoryImpl.upsertHistory suppresses exceptions. New feedback writes must not silently suppress persistence failures. Cancellation must propagate.

### 27.3 Incognito evidence and unresolved concurrency guarantee

- GetIncognitoState.await(sourceId) reads global Incognito and resolves the source's extension package before checking the per-extension package set. It is a point-in-time read, not a lock with SQL.
- subscribe(sourceId) combines global preference, per-extension set, and extension package flow.
- An unresolved extension package currently results in false after the global check.
- ReaderViewModel snapshots Incognito once during init and later checks the cached Boolean for progress/history/tracker writes. ReaderActivity observes global mode only and finishes when global mode becomes disabled; per-extension changes are not covered by the inspected observer.
- BasePreferences.incognitoMode and SourcePreferences.incognitoExtensions are public Preference properties. ToggleIncognito mutates the per-extension set. Every writer/call site has not yet been established, so strict serialized privacy cannot be claimed.

Data must not import app-layer GetIncognitoState. Proposed dependency direction: domain policy interface, app implementation bound to GetIncognitoState, data repository injection. A read immediately before SQL mutation provides boundary-snapshot semantics only. Strict serialization would require every Incognito preference mutation and feedback write to share one coordinator, after all mutation call sites are found and routed through it.

### 27.4 Rollback and Incognito tests required

- Typed rollback after an earlier write restores old binding/state.
- Exception after first write rolls back and propagates.
- afterRollback runs and afterCommit does not on rollback; inverse on success.
- Unique collision and stale/missing target leave records unchanged.
- Cancellation rolls back and propagates.
- Global/per-extension Incognito policy combinations, preference changes, extension mapping changes, repository no-write under Incognito, source-changing rebind checks, and optional shared-coordinator race tests.

### 27.5 Test infrastructure gap

No data/src/test or data/src/androidTest files exist in the inspected tree. data/build.gradle.kts has no explicit test driver/testImplementation dependency. app has JUnit Jupiter, MockK, Kotest assertions, and coroutines-test, but those are app-scoped. A real in-memory SQLite driver compatible with the generated suspending Database must be selected before repository rollback tests can be implemented. Mocking generated queries alone is not sufficient evidence for SQLite rollback.

No schema, migration, repository, policy interface, test, or runtime behavior changed.


## 28. Incognito mutation-path and strict-serialization audit — 2026-12-27

### 28.1 Verified writers

- Per-extension UI callback: `ExtensionDetailsScreen` → `ExtensionDetailsViewModel.toggleIncognito` → `ToggleIncognito.await` → `SourcePreferences.incognitoExtensions.getAndSet`.
- Global user-facing switch: `MoreScreen` → `MoreViewModel.incognitoMode` → `PreferenceMutableState` directly writes the global preference.
- Global relaunch reset: `MainActivity` resets `BasePreferences.incognitoMode` to false on relaunch.
- No additional global enable switch was found in the inspected SettingsAdvanced, SettingsSecurity, or Reader settings.
- Important additional writer: `PreferenceRestorer.restoreApp` can restore `incognito_extensions` through the generic StringSet preference branch.
- Global `incognito_mode` is app-state-prefixed and excluded by `PreferenceBackupCreator`; ordinary `incognito_extensions` is eligible for app backup.

### 28.2 Read-only paths / compatibility boundaries

- GetIncognitoState reads global and per-extension state; subscribe also observes ExtensionManager package mapping.
- MainActivity uses it for BrowseSourceRoute banner and separately pops source routes when global mode becomes false.
- ReaderActivity finishes on global mode becoming false.
- ReaderViewModel snapshots effective state once and uses that snapshot for progress/history/tracker guards.
- BrowseSourceViewModel uses it to avoid changing last-used source.
- EditText.setIncognito only changes IME no-personalized-learning flags while global mode is active.
- Per-extension details state observes the package set and updates its switch.

Do not change these Mihon UI/Reader/navigation semantics for Home feedback.

### 28.3 Feasibility conclusion

Strict serialization of known Incognito preference writes against feedback writes is feasible without changing existing user-visible Mihon behavior, if all known writers share one app-scoped coordinator:

1. The global More switch writes through the coordinator while retaining its existing observed state.
2. ToggleIncognito read-modify-write becomes suspending and coordinator-protected.
3. MainActivity's existing relaunch reset is protected by the same coordinator.
4. PreferenceRestorer.restoreApp protects the full app-preference restore operation. The current backup restores `incognito_extensions`, not global `incognito_mode`.
5. Feedback persistence holds the same coordinator from policy snapshot through SQL commit/rollback.

The backup format, values, reset-on-relaunch, switch behavior, route navigation, Reader behavior, banner, and keyboard behavior remain unchanged. The only intended difference is deterministic ordering and prevention of lost concurrent per-extension set updates.

### 28.4 Limits

- Preference properties remain publicly mutable, so future direct writers could bypass the coordinator. Encapsulate or guard call sites.
- ExtensionManager package load/unload/remapping is not covered by the preference coordinator.
- GetIncognitoState currently returns false when a non-null source has no loaded extension package. Feedback must treat unresolved source identity as unknown/fail-closed without changing Mihon's existing GetIncognitoState behavior. Distinguishing known built-in sources from unloaded extension sources still requires a source-manager audit.
- Never claim complete strict privacy until source identity resolution and future writer enforcement are covered.

### 28.5 Required tests

Coordinator ordering, concurrent extension toggle no-lost-update, MainActivity relaunch reset, app backup restore atomic visibility, unchanged route/Reader/banner/IME behavior, unknown extension fail-closed, extension unload/reload race, and coordinator held through SQL commit/rollback/cancellation.

No implementation or tests were created. No SQLDelight schema/migration or Mihon behavior changed.


## 29. SourceManager and extension lifecycle follow-up — 2026-12-27

### 29.1 Source classification evidence

- `domain/.../SourceManager.kt` exposes active source lookup and stub lookup.
- `app/.../AndroidSourceManager.kt` builds active sources from loaded extensions plus `LocalSource.ID`.
- `get(sourceKey)` returns null when the source is not currently active.
- `getOrStub` can return StubSource for an inactive source; StubSource has ID, language, and name only, no package identity.
- `ExtensionManager.getExtensionPackage(sourceId)` resolves only currently loaded extensions and returns null otherwise.

Thus LocalSource is the known built-in source. A missing non-local source may be an unloaded extension and must not be interpreted as non-Incognito for Home feedback.

### 29.2 Feedback policy consequence

Use a feedback-only adapter without changing Mihon's existing GetIncognitoState behavior:
- null source ID → unknown, reject write;
- LocalSource.ID → check global Incognito only;
- active extension with package mapping → check global OR package membership;
- missing/unloaded non-local source → unknown, fail closed.

Do not infer package identity from StubSource name/language.

### 29.3 Lifecycle boundary

ExtensionManager loaded-map and AndroidSourceManager source-map updates are independent of the preference coordinator. Resolve a package snapshot before entering the coordinator; do not wait for extension initialization while holding it. Then, under the coordinator, read global/per-extension preferences and hold through SQL commit/rollback. If a source ID could be rebound to a different package during the operation, require a source identity generation/token or a separate remapping serialization mechanism; do not silently reclassify.

### 29.4 Conclusion

The strict preference-write coordinator remains feasible without changing Mihon user-visible behavior. It does not lock extension installation/uninstallation. The feedback-only source policy must fail closed for unresolved non-local sources while continuing to allow LocalSource when global Incognito is off.

No implementation, tests, schema, migration, or app behavior changed.


## 30. Incognito coordinator and feedback policy implementation — 2026-12-27

**Status:** Implemented on `feature/home-personalization-foundation`; no schema or migration.

### 30.1 Shared coordinator and mutation paths

- Added app-scoped `IncognitoWriteCoordinator` in the domain module. Its suspending critical section is held until the caller returns and is released in `finally`.
- Routed the global More switch setter, MainActivity relaunch reset, per-extension ToggleIncognito read-modify-write, and `PreferenceRestorer.restoreApp` through the same instance.
- The More switch still observes the existing Preference Flow. Its write now runs in `viewModelScope` rather than mutating the Preference directly from the Compose state delegate.
- The per-extension switch likewise launches the now-suspending use case from `viewModelScope`.
- App restore is serialized as a whole. Source-specific preference restore remains separate because it uses a different per-source SharedPreferences store.

### 30.2 Backup finding corrected

The previous §28.1 statement that both Incognito keys are included in app backups was incorrect:
- `incognito_mode` is app-state-prefixed and excluded by the backup creator.
- `incognito_extensions` is included and can be restored.
- A test now protects this compatibility boundary. Backup models and wire format are unchanged.

### 30.3 Feedback-only source policy

- Domain exposes `HomeFeedbackIncognitoPolicy` and a source identity snapshot type.
- App adapter resolves LocalSource directly; other IDs must resolve to a currently loaded extension package. Null and unresolved IDs become Unknown.
- Unknown fails closed. Global Incognito blocks all sources. LocalSource checks only global state. Extension identities check global state and the captured package membership.
- Source resolution happens before coordinator acquisition; preference evaluation must happen inside the coordinator. Future feedback persistence must hold the coordinator through the SQL transaction.
- The adapter does not alter Mihon's existing `GetIncognitoState`.
- Extension lifecycle is not serialized. Captured package identity avoids reclassifying an unload as non-Incognito; source ID reuse/remapping still needs an explicit identity-generation/lifecycle decision before schema finalization.

### 30.4 Tests added

- Coordinator ordering: feedback-first and Incognito-first.
- Policy: unknown/unloaded, LocalSource, active extension package membership, global override.
- Restore: app preference restore waits for the coordinator before applying `incognito_extensions`.
- Backup compatibility: global app-state key remains excluded and extension preference remains eligible.

These tests are present in source. Their CI execution is not yet verified. There is no feedback repository or SQL transaction yet, so lock retention through feedback commit/rollback remains a future repository-level test. No schema, migration, APK build, or device test was performed.


### 30.5 CI validation result

- Workflow: **Build & Test**, run [#52089208967](https://github.com/beyonderbliss/yomira/actions/runs/52089208967).
- Tested head: `bf8f78a70700a23d19565ed6b18299dbb800ead9`.
- Spotless: **passed**.
- `testDebugUnitTest`: **passed**, including the added coordinator ordering, source-policy, restore-serialization, and backup compatibility tests.
- `verifySqlDelightMigration`: **passed**.
- Overall job: **success**.
- This validates the implementation and current test coverage. It does not validate a feedback SQL transaction because no feedback repository or schema exists yet; that test remains required when persistence is introduced.


## 31. Reconciled Home, Source Health, and Incognito baseline — 2026-12-27

- The reconciliation branch now includes the five commits that had been missing from its ancestry relative to `main`. Their file-level changes were already present in the Ruby branch; the merge commit records both histories without replacing the Source Health implementation.
- The branch's stronger `yomira-integration-check.yml` command (`./gradlew check verifySqlDelightMigration`) is intentionally retained instead of being downgraded to the less comprehensive `./gradlew check` from `main`.
- The Home Personalization contract and Incognito coordinator/policy implementation are now restored on this branch. Source Health remains an operational evidence system, not a taste signal or recommendation engine input.
- Migration `23.sqm` remains an additive Source Health event-table migration. It does not alter Incognito preferences or add Home feedback storage.
- Validation of the combined branch is pending the integrated CI run. No APK build or Android device test is claimed here.
