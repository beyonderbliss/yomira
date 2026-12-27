# Current reconciliation status — 2026-12-27

**Status:** The former branch plan below is a historical snapshot and is superseded by the completed reconciliation record in §8. It does not describe the current branch names, current branch relationship, or current authorization.

**Current integration branch:** `reconcile/home-foundation-on-source-health`  
**Source Health branch head before reconciliation:** `bd85aa4d5c03e81a51eb8c4949daf1df7bae8dd9`  
**Main head reconciled:** `4358879ab8176b4ed45c610aabf7aebd0dcd1804`  
**Merge commit:** `9d58d3ff70036d73239ef7421281ea598c0eb84f`  
**PR #8 source head selectively integrated:** `ca99bb110bc943b7438fae33fc651f2f2a5705b3`

The current work preserves the Source Health implementation and retains the branch's stronger integration workflow. It does not merge into `main`; final PR review/merge remains a separate action.

---

# Yomira Branch Reconciliation Plan

**Status:** Audit complete; integration not started  
**Prepared:** 2026-12-25  
**Scope:** `feature/source-health-p0-1-event-foundation` and `feature/yomira-continuous-development`  
**Execution constraint:** Planning/documentation only. No merge, rebase, cherry-pick, build, or GitHub Actions run is authorized by this plan.

## 1. Executive decision

Use `feature/source-health-p0-1-event-foundation` as the proposed integration base because it contains the current Source Health / Observation Layer work and the shared collaboration and product-context documents. Preserve `feature/yomira-continuous-development` as the source of the Yomira application identity and its manual development-build workflow.

Do not merge either branch wholesale yet. First create a dedicated integration branch from the Source Health branch, then transplant the small, reviewed set of continuous-development changes. Keep both source branches unchanged until integration has passed its validation gates.

This is a technical recommendation, not permission to change application identity or migrate user data. The final package identity and migration policy remain product-owner decisions.

## 2. Verified branch snapshot

Comparison was performed against the live GitHub refs on 2026-12-25.

| Item | Source Health branch | Continuous Development branch |
|---|---|---|
| Branch | `feature/source-health-p0-1-event-foundation` | `feature/yomira-continuous-development` |
| Head commit | `4b745d26c173e0ca70c1d5922c34ba99e9486e9e` | `d80c1a118501d92d9d0fe8a577f7e580f971cd6c` |
| Relationship to other branch | 27 commits ahead | 3 commits ahead |
| Shared merge base | `431721f86dada68cb171b9378f51d62cbdf770f9` | Same |

The branches are **diverged**. The Source Health branch contains 27 commits not in Continuous Development; Continuous Development contains 3 commits not in Source Health.

### Changes unique to Continuous Development

The branch comparison identifies three changed paths:

- `.github/workflows/yomira-development.yml` — manually triggered ARM64 debug build workflow.
- `app/build.gradle.kts` — changes the base application ID.
- `docs/YOMIRA_DEVELOPMENT.md` — development signing, artifact, and install/update guidance.

### Changes unique to Source Health

The Source Health branch contains the Observation / Source Health implementation and its supporting contracts and knowledge documents, including:

- Observation domain types and operation/outcome taxonomy.
- Source Observation Service and Android network-context provider.
- Local SQLDelight event storage, mapper, and migration `23.sqm`.
- Reader, page-loader, and chapter-cache observation call sites.
- Source Health contract.
- Yomira Collaboration Protocol and shared product context / cross-review.

The comparison showed no additional shared changed path beyond `app/build.gradle.kts`. This makes the application Gradle file the known direct content conflict; it does not remove the need for integration validation.

## 3. Confirmed integration risks

### R1 — Application identity conflict

The Source Health branch currently declares:

- Namespace: `eu.kanade.tachiyomi`
- Application ID: `app.mihon`
- Debug suffix: `.dev`

The Continuous Development branch declares the same namespace but changes the base application ID to `app.yomira`; its documented debug identity is `app.yomira.dev`.

**Impact:** These are different Android package identities. An install using `app.yomira.dev` is not an in-place update of an existing `app.mihon.dev` install. Android will not automatically transfer app-private data between them.

**Proposed direction:** Treat `app.yomira` / `app.yomira.dev` as the intended Yomira identity, subject to Nyx's confirmation before any release/install transition. Preserve the existing Mihon installation and data until a tested backup/restore or migration path is available.

### R2 — Build workflow prerequisites

The Continuous Development workflow:

- Runs only through `workflow_dispatch`.
- Builds the ARM64 debug APK using `assembleDebug -Pdist=ci`.
- Optionally runs Spotless, debug unit tests, and SQLDelight migration verification.
- Requires four repository Actions secrets for persistent debug signing.
- Uploads a seven-day Actions artifact; it does not publish a GitHub Release or a separate private binary repository.

**Impact:** The workflow must not be described as a private binary publishing system. Its successful execution also depends on the signing secrets existing and being valid; their current repository configuration was not verified in this audit.

**Required preflight:** Confirm the four signing secrets and persistent signing-certificate continuity before the first build. Do not expose secret values in repository files, issues, or chat.

### R3 — SQLDelight migration continuity

The Source Health branch adds migration `23.sqm` and the matching `source_health_event.sq` table/query definitions. Both branches share the same migration `22.sqm` content and the same `data/build.gradle.kts` configuration in the files inspected.

**Impact:** The migration is additive in the Source Health branch and has no same-path conflict with the Continuous Development changes. However, migration ordering, generated schema snapshots, migration verification, and preservation of existing library data must be checked on the eventual combined branch. A source-level comparison is not proof that an upgrade path runs correctly on an installed database.

### R4 — Branding and package namespace are separate concerns

The Continuous Development branch changes `applicationId`, but keeps the Kotlin/Android namespace `eu.kanade.tachiyomi`. The Gradle file also retains an upstream-oriented GraphQL User-Agent string containing “Mihon”.

**Impact:** Changing the application ID does not complete a full namespace or user-visible branding migration. Do not perform a broad package rename as part of branch reconciliation; audit those concerns separately and only when required.

### R5 — Validation has not been performed

This audit inspected refs, diffs, and selected source/configuration files. It did not run Gradle, unit tests, migration verification, an APK build, or an install/upgrade test.

## 4. Recommended integration sequence

### Phase A — Preserve and stage

1. Re-read both branch heads immediately before integration.
2. Create a new integration branch from the then-current Source Health head.
3. Leave both source branches untouched.
4. Record the exact source SHAs in the integration notes.

### Phase B — Port the Continuous Development changes narrowly

1. Resolve `app/build.gradle.kts` deliberately: apply the approved Yomira application ID while retaining all unrelated Source Health branch configuration.
2. Add `.github/workflows/yomira-development.yml`.
3. Add `docs/YOMIRA_DEVELOPMENT.md`.
4. Review the workflow's signing assumptions and artifact wording; do not add secrets or trigger the workflow during this phase.

Prefer a reviewed transplant of the relevant commits or equivalent narrow patches. Do not merge the entire Continuous Development branch without checking its exact three-commit history and resulting diff.

### Phase C — Reconcile data and identity

1. Confirm migration `23.sqm` is the next valid migration after the shared migration `22.sqm`.
2. Confirm SQLDelight schema snapshots and generated sources are consistent with the migration.
3. Run migration verification and relevant unit tests only when explicitly scheduled.
4. Define and test a backup/restore path before asking Nyx to replace an existing Mihon/Yomira installation.
5. Verify the resulting package IDs for all relevant build variants.

### Phase D — Integration acceptance

The integration branch is ready for a deliberate build only when:

- Both source branches' intended changes are present.
- No unrelated Source Health instrumentation or product-context changes were lost.
- Application ID and debug signing identity are explicitly confirmed.
- SQLDelight migration verification passes.
- Relevant unit/format checks pass.
- The APK identity and upgrade behavior are verified on a test install, with existing library data backed up.
- The manual build workflow is confirmed to target the intended branch and artifact identity.

## 5. Explicit non-goals

This plan does not authorize:

- Merging, rebasing, or deleting either source branch.
- Changing the package ID on an existing user installation.
- Uninstalling an existing Mihon/Yomira app or migrating its private data without a verified procedure.
- Renaming all Kotlin packages or rewriting upstream namespaces.
- Publishing APKs to a separate binary repository.
- Running GitHub Actions, Gradle builds, or tests now.
- Changing VPN behavior, source access behavior, or Source Health product policy.

## 6. Decisions and follow-up

| Topic | Current disposition |
|---|---|
| Proposed integration base | Source Health branch |
| Proposed Yomira application ID | `app.yomira`; requires product-owner confirmation before rollout |
| Existing Mihon app data | Preserve; require backup/restore validation |
| Development build delivery | Manual Actions artifact, seven-day retention; no separate private binary publishing |
| SQLDelight migration 23 | Carry forward; verify on combined branch |
| Build / Actions | Not run; wait for explicit build approval |

## 7. Evidence and freshness

All branch relationship, head SHA, file-path, application-ID, workflow, and migration statements above are based on the GitHub state inspected on 2026-12-25. Re-fetch both branch heads and re-run the comparison before implementing because branch refs may advance.

Evidence labels:
- **Verified:** branch divergence, merge base, head SHAs, changed paths, application IDs, workflow trigger/artifact behavior, shared migration 22, and Source Health migration 23 as read from repository files.
- **Not verified:** presence/validity of Actions signing secrets, successful build/test execution, actual migration behavior on an installed database, and backup/restore behavior.
- **Proposed:** integration base and sequence; these are recommendations, not completed repository changes.


## 8. Current reconciliation record — 2026-12-27

### 8.1 Main ancestry reconciliation

The current branch had been diverged from `main` by 102 commits ahead and 5 behind. The five missing commits were inspected individually:

| Commit | Change | Reconciliation |
|---|---|---|
| `b7194d98e2a20ff67fc131cba4b5f2c58048f9ee` | Hybrid CI policy, integration workflow rename, YCP 1.3 | `build.yml` and YCP 1.3 were already identical. The branch's integration workflow was intentionally retained because it runs `check verifySqlDelightMigration`, a stronger validation command than main's `check`. |
| `df8c49ab3c815f1d63177d9ed380f8a6b0600f38` | Manual debug APK workflow | Already present with the same file content. |
| `e0efbfdb825657b656d79aaace3b3aa4249110f9` | ARM64 debug artifact workflow adjustment | Already present with the same file content. |
| `f3c393c26d135ed3c8e11129a733536b22d1a1f7` | Continue Reading cover enhancement and smoke-test audit update | HomeTab and Home audit were already identical to main. |
| `4358879ab8176b4ed45c610aabf7aebd0dcd1804` | Recently Read and New in your library local Home sections | All related Home, history/update repository, SQLDelight view, domain API, and Indonesian translation changes were already present. The branch's base translation file is a superset containing Source Health strings as well as the Home labels. |

Because the file-level changes were already present, no source files were overwritten from main. A merge commit `9d58d3ff70036d73239ef7421281ea598c0eb84f` was created with the reconciled branch and main as its two parents. The existing Source Health tree was preserved.

### 8.2 Selective PR #8 integration

PR #8 was not merged wholesale. Its Incognito coordination implementation, feedback-only source policy, focused tests, and Home Personalization contract were selectively integrated:

- One app-scoped `IncognitoWriteCoordinator` serializes the global More switch, per-extension toggle, relaunch reset, notification action that disables Incognito, and app-preference restore writes.
- The feedback-only source policy distinguishes LocalSource, active extension identity, and Unknown. Unknown/unloaded non-local identities fail closed.
- Source identity is resolved before entering the coordinator; preference evaluation occurs while holding it.
- App preference restore is serialized as one operation. The Mihon backup representation is unchanged.
- Ordering tests cover feedback-first and Incognito-first acquisition. Additional tests cover source policy, restore serialization, and backup-key compatibility.
- Existing `GetIncognitoState`, Reader lifecycle, route navigation, Incognito banner, keyboard behavior, and backup wire format are not intentionally changed.

The implementation does not yet include a feedback repository or feedback SQL transaction. Therefore the required future guarantee—holding the same coordinator through feedback SQL commit/rollback/cancellation—remains an implementation gate when persistence is added. The coordinator does not serialize extension installation/uninstallation or arbitrary future direct writes to public Preference properties.

### 8.3 Home Personalization / Source Health alignment

The restored `home-personalization-contract.md` is a proposed local-first contract, not an implemented recommendation engine or feedback store. The contract now explicitly states:

- Source Health is operational evidence scoped to source, operation, and observed network context; it is not a taste, popularity, or manga-identity signal.
- Current Home sections remain independent of Source Health. No recommendation runtime dependency, active probe, extension request, VPN action, or migration is introduced.
- Future discovery may use only fresh, relevant Source Health evidence as optional availability context; missing/stale evidence remains unknown.
- Incognito feedback writes use the separate coordinator/policy boundary. Source Health observation/evaluation does not acquire that coordinator or alter Incognito preferences.

### 8.4 Migration 23 audit

`data/src/main/sqldelight/tachiyomi/migrations/23.sqm` creates only `source_health_event` and its three indexes. It has no Incognito preference writes, no Home feedback table, and no foreign key to extension/source records. The matching `source_health_event.sq` defines the same columns and indexes plus event insert/query/retention operations. Migration numbering is sequential after `22.sqm`.

### 8.5 Validation boundary

The historical CI run cited in PR #8 validated its earlier source head `bf8f78a70700a23d19565ed6b18299dbb800ead9`; it is not proof for this combined branch. The integrated baseline must be validated on its own current head. No APK build or Android device test is claimed in this record.


### 8.6 Combined baseline validation — PASS

- Pull request: [#10](https://github.com/beyonderbliss/yomira/pull/10)
- Validated head: `c9bf6633229981df568eb6195d4fb52ab43e85ee`
- Build & Test run: [#52095440746](https://github.com/beyonderbliss/yomira/actions/runs/52095440746)
- Workflow conclusion: `success`
- `spotlessCheck`: passed
- `testDebugUnitTest`: passed
- `verifySqlDelightMigration`: passed

This is exact-commit evidence for the combined source baseline. It does not constitute APK build or Android device validation. The validation ledger is updated accordingly. No merge into `main` is performed by this reconciliation.


### 8.7 Final review corrections — 2026-12-27

The final PR review found two issues and corrected them on the reconciliation branch:

1. The branch had accidentally added a second signed development-build workflow and signing-secret instructions to the public source repository. Both `.github/workflows/yomira-development.yml` and `docs/YOMIRA_DEVELOPMENT.md` have been removed. The existing private `beyonderbliss/yomira-build` controller remains the sole place for signing secrets and private APK artifacts.
2. Extension Details previously loaded the latest 1,000 Source Health events globally and filtered to the selected extension afterward. A busy unrelated source could therefore crowd out all observations for a quieter extension. The repository now supports source-scoped retrieval, SQL filters by source IDs before applying the limit, and Extension Details uses that path. A repository test covers an older requested-source event being returned despite a newer unrelated event.

### 8.8 Application identity migration note

The combined branch changes the production application ID from `app.mihon` to `app.yomira`; the debug variant is `app.yomira.dev`. Android treats these as a different application identity. An APK using the new ID cannot update the old `app.mihon` install in place, and Android does not transfer app-private data automatically. Preserve the old installation until a library backup is verified and restored into the new identity. The private development signing key preserves in-place updates only among builds using the same `app.yomira.dev` ID and certificate. This transition needs Nyx's explicit acceptance before merge/rollout.

### 8.9 Validation status after final-review corrections

The earlier Build & Test PASS on `c9bf663` remains valid for that exact earlier head only. The source-scoped retrieval correction changes Kotlin and SQLDelight query code, so a new Build & Test run must pass on the latest PR head before this review can be closed. No APK build, private signing, or Android device test has been performed.


### 8.10 Complete global Incognito writer coverage

The final review found one additional global writer: the system notification action handled by `App.DisableIncognitoReceiver`. It previously wrote `incognitoMode` directly. The receiver now uses `goAsync()` and the same app-scoped `IncognitoWriteCoordinator`, then finishes the pending broadcast in a `finally` block. The global More switch, relaunch reset, notification reset, per-extension toggle, and app-preference restore now all route through the shared coordinator. This correction requires fresh CI validation.


### 8.11 Reader-path performance watch item

Source observation persistence is best-effort with respect to failures, but `SourceObservationService.observe` currently awaits the local SQL insert at its call site. Reader page-list/image and cache call sites therefore wait for the diagnostic insert to complete. This is not a correctness blocker established by the current tests, but it is a performance risk to measure during the later consolidated Android smoke test. Watch first-page latency, rapid page turns, and multi-page load-ahead. If measurable contention appears, move writes behind a bounded, best-effort queue without allowing diagnostics to backpressure the reader.


### 8.12 Final review validation — PASS

- Current PR #10 head: `0c16aaec6b595dc1c676f599f3ca3ebb94d48e1b`
- Build & Test run: [#52097955136](https://github.com/beyonderbliss/yomira/actions/runs/52097955136)
- `spotlessCheck`: passed
- `testDebugUnitTest`: passed
- `verifySqlDelightMigration`: passed

This run includes the source-scoped Source Health query and the notification Incognito writer correction. It passed on the exact current PR head. No APK build or Android device test was performed. PR #10 was merged into `main` on 2026-12-27 after Nyx accepted the application identity transition and explicitly authorized the merge. Squash merge commit: `fd3bd9c13ce876ad71198b68ff0b5631da303d94`.


### 8.13 PR #10 merge and private build controller alignment — 2026-12-27

- PR #10 was merged into `main` by squash after explicit product-owner authorization.
- Merge commit: `fd3bd9c13ce876ad71198b68ff0b5631da303d94`.
- The PR head had a fresh successful Build & Test run #52098529439 on exact SHA `a4c483e431a232bcb2c88d97b7952c5bb07c2d40`.
- The private controller `beyonderbliss/yomira-build/.github/workflows/yomira-development.yml` now defaults `source_ref` to `main`; the change was verified on private repository main at blob `ffd5ee1f7890360f86fffd02c497262bd931af4f`.
- No APK build or Android device test was triggered. The consolidated Home batch build remains deferred.
