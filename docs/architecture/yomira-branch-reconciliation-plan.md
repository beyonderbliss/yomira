# Yomira Branch Reconciliation Plan

**Status:** Historical source-branch audit; current integration status recorded in §1.1  
**Prepared:** 2026-12-25  
**Historical scope:** `feature/source-health-p0-1-event-foundation` and `feature/yomira-continuous-development`  
**Execution constraint:** Planning/documentation only. No merge, rebase, cherry-pick, build, or GitHub Actions run is authorized by this plan.

## 1. Historical executive decision (superseded)

The recommendation below was written before the dedicated integration branch and PR #2 existed. It is retained as historical context, not as the current execution plan.

Use `feature/source-health-p0-1-event-foundation` as the proposed integration base because it contains the current Source Health / Observation Layer work and the shared collaboration and product-context documents. Preserve `feature/yomira-continuous-development` as the source of the Yomira application identity and its manual development-build workflow.

Do not merge either branch wholesale yet. First create a dedicated integration branch from the Source Health branch, then transplant the small, reviewed set of continuous-development changes. Keep both source branches unchanged until integration has passed its validation gates.

This was a technical recommendation, not permission to change application identity or migrate user data. The final package identity and migration policy remain product-owner decisions.

## 1.1 Current integration status — 2026-12-25

The active reconciliation is now tracked by PR [#2 — Sync Home foundation into Source Health integration candidate](https://github.com/beyonderbliss/yomira/pull/2).

| Item | Current verified state |
|---|---|
| PR state | Open; not merged |
| PR direction | `main` → `integration/home-source-health-sync` |
| PR head | `main` at `3b08ae821de00590ce27e26694759ca0d87ceeec` |
| Integration branch at the start of this documentation refresh | `4d91694618dd1adb2e2febfbb4d910b4ade10f5e` |
| Live branch relationship | Diverged; integration branch has 85 commits not in `main`, while `main` has 8 commits not in the integration branch |
| Merge base | `431721f86dada68cb171b9378f51d62cbdf770f9` |
| Documentation refresh commits | `c7f2a4ad726ef879b1932ba28e9d22c636dd3281` (reconciliation plan), then `d1772980476d20f12b3cabd7135a69cbb73fa56e` (Source Health contract) |

The PR brings the Home foundation into the Source Health integration candidate. The Home contribution establishes the Home primary destination, moves History under More without removing its existing screen, and adds the local-first Continue Reading slice. It does not yet consume Source Health assessments or add recommendation/network behavior. That separation is intentional for this phase.

The earlier source-branch comparison below remains useful for understanding why the integration branch exists, but its proposed branch-creation/transplant sequence is no longer the active plan. Do not use its old head SHAs as current branch references; refresh PR and branch refs before any merge or build decision.

## 2. Historical source-branch snapshot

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

## 3. Historical integration risks to re-check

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

## 4. Historical integration sequence (superseded by §1.1)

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
