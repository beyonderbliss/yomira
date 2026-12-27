# Yomira Validation Ledger

**Purpose:** Identify which validation result counts at each project stage.
**Policy:** Follow [Yomira Collaboration Protocol](yomira-collaboration-protocol.md), section 7.1. This ledger explains evidence; GitHub Actions remains the source of live run status.

## The rule

A stage is validated only when its required check passes on the exact commit being evaluated.

- Do not require every workflow to be green.
- Ignore runs for unrelated branches, workflows, or older commits.
- A newer commit needs fresh evidence; an older green run does not validate it.
- `cancelled`, `skipped`, or `not run` is not a failure. It is not a passing result either.
- A failed required check blocks only the stage it validates.
- Do not rerun successful workflows merely to make the Actions page look uniformly green.

## Which workflow matters?

| Stage | Required evidence | What it proves |
|---|---|---|
| Pull request targeting `main` | **Build & Test** | Formatting, debug unit tests, and SQLDelight migration verification for relevant code changes. |
| Ready integration batch / milestone | **Yomira Integration Check** (manual) | Repository-wide `./gradlew check verifySqlDelightMigration` on the selected branch and exact commit. |
| Installable Android test build | **Private Development Build** in `yomira-build`, only when approved | The selected source ref can produce a privately signed development APK. |
| Device readiness | **Android smoke test** | The APK installs/updates and tested behavior works on an actual device. CI alone cannot prove this. |

The integration check includes the Source Health Evaluator tests. A separate focused evaluator-only workflow is not a required gate; use targeted local tests for diagnosis when appropriate.

## Status words

- **PASS** — required workflow completed successfully on the exact commit.
- **RUNNING** — required workflow is still executing.
- **BLOCKED** — required workflow failed on the current commit.
- **PENDING** — required workflow has not produced a result for the current commit.
- **NOT REQUIRED** — workflow is unrelated to the current change or stage.

Never label a stage PASS based on a different branch or an older SHA.

## Workflow boundaries

- `Build & Test` runs only on pull requests targeting `main` and matching its path filters.
- Integration and feature branch pushes do not trigger Actions.
- `Yomira Integration Check` is manual and runs `./gradlew check verifySqlDelightMigration`.
- Public validation does not assemble or publish APKs or expose signing secrets.
- APK signing and private development artifacts belong in `beyonderbliss/yomira-build` and require explicit approval.
- Device smoke testing is a separate product-readiness check, not another GitHub Actions workflow.
- Documentation-only changes do not need an application build or Actions run.
- Do not trigger duplicate workflows for the same validation scope.

## Operating sequence

```text
Code change
   |
   v
Feature / integration branch
   |
   v
Manual Yomira Integration Check when the change group is ready
   |
   v
Pull request targeting main
   |
   v
Automatic Build & Test (path-filtered)
   |
   v
Review and explicit merge decision
   |
   v
Private Development Build (only when an APK is needed and approved)
   |
   v
Android smoke test
```

This sequence is conditional. Documentation-only work uses proportionate review and does not need an application build. The full integration check is run at meaningful integration points, not after every commit.


## Reconciled Home + Source Health + Incognito baseline

| Item | Result |
|---|---|
| Pull request | [#10 — Reconcile Source Health, Home Personalization, and Incognito foundation](https://github.com/beyonderbliss/yomira/pull/10) |
| Validated head | `c9bf6633229981df568eb6195d4fb52ab43e85ee` |
| Build & Test run | [#52095440746](https://github.com/beyonderbliss/yomira/actions/runs/52095440746) |
| Workflow conclusion | **PASS** |
| `spotlessCheck` | PASS |
| `testDebugUnitTest` | PASS |
| `verifySqlDelightMigration` | PASS |
| APK build / device test | Not required for this source-validation stage; not performed |

The run completed successfully on the exact PR #10 head. This validates formatting, debug unit tests, and SQLDelight migration verification for this combined baseline. It does not validate a privately signed APK or Android device behavior. A later source commit requires fresh validation under the rule above.


## Final review follow-up — pending validation

The final review identified and corrected two issues after the previously validated baseline:

- Removed the duplicate public-repository development signing workflow and its public workflow guide. APK signing and artifact production remain exclusively in the private `beyonderbliss/yomira-build` controller.
- Added source-scoped Source Health retrieval. Extension Details now filters by its own source IDs in SQL before applying the 1,000-event limit, so other busy extensions cannot crowd out its observations.

These are source changes after the earlier passing run `c9bf663`. A new Build & Test run on the current PR head is required; the earlier PASS does not validate these follow-up changes.


The final review also added the notification-triggered global Incognito reset to the shared coordinator. This is another application-source change after the previous run; validate the latest PR head before closing the review.


The first final-review Build & Test attempt on `621e863` (run [#52097160925](https://github.com/beyonderbliss/yomira/actions/runs/52097160925)) stopped at `spotlessCheck` because the new fake repository method in `SourceHealthEvaluatorTest.kt` needed multiline formatting. The exact formatting correction is committed as `c5191f9`. Unit tests and SQLDelight migration verification were skipped by the workflow after the formatting failure. A fresh run on the corrected head is required.


The corrected run `#52097416422` passed Spotless and the new source-scoped repository test, then exposed one additional compile error: `SourceObservationServiceTest.FakeRepository` had not implemented the new repository method. That test fake is now updated in commit `57712de`. The run's unit-test task failed before SQLDelight migration verification; a fresh run on the latest head is required.


## Final review validation — PASS

| Check | Result |
|---|---|
| PR head | `0c16aaec6b595dc1c676f599f3ca3ebb94d48e1b` |
| Build & Test run | [#52097955136](https://github.com/beyonderbliss/yomira/actions/runs/52097955136) |
| `spotlessCheck` | PASS |
| `testDebugUnitTest` | PASS |
| `verifySqlDelightMigration` | PASS |

This run passed on the exact current PR head after the final-review source corrections. It validates formatting, debug unit tests, and SQLDelight migration verification. It does not validate a privately signed APK or Android device behavior.


## Home Feedback Persistence — first validation checkpoint

| Check | Result |
|---|---|
| PR | [#11 — Add local Home feedback persistence foundation](https://github.com/beyonderbliss/yomira/pull/11) |
| Reviewed code head | `5adf349ccc45fea4062657e6a99a404953ecf7a3` |
| Build & Test run | [#73](https://github.com/beyonderbliss/yomira/actions/runs/52105962772) |
| `spotlessCheck` | PASS |
| `testDebugUnitTest` | PASS |
| `verifySqlDelightMigration` | PASS |
| APK build / device test | Not performed; consolidated Home batch remains deferred |

Run #73 validates the first persistence implementation on its exact code head. Explicit orphan deletion and confirmed Clear All were added afterward and require fresh validation; see the next checkpoint below.


## Home Feedback Persistence — SQLDelight parser correction

| Check | Result |
|---|---|
| PR | [#11 — Add local Home feedback persistence foundation](https://github.com/beyonderbliss/yomira/pull/11) |
| Failed run | [#93](https://github.com/beyonderbliss/yomira/actions/runs/52108059560) |
| Failed stage | `:data:generateDebugDatabaseInterface` during `testDebugUnitTest` setup |
| Root cause | In `home_feedback.sq` and migration `24.sqm`, a table-level `CHECK` constraint appeared before the remaining column declarations. SQLDelight's parser expected another table constraint at that point and rejected `remote_url`. |
| Correction | Moved the source-kind/package consistency `CHECK` after all column declarations in both the SQLDelight schema and migration. Column-level checks and the unique `(source_id, remote_url)` constraint remain unchanged. |
| Corrective commit | `6a61ffe7d2e1d40acf850278c44f7d945296cd1c` (schema and migration correction; contract note follows) |
| Follow-up validation | [#94](https://github.com/beyonderbliss/yomira/actions/runs/52108530079) — CANCELLED; superseded by subsequent PR synchronize runs |

Run #93 passed `spotlessCheck` but failed before executing repository unit tests. `verifySqlDelightMigration` was skipped as a consequence. The corrected source and migration now share the same valid table-constraint ordering; Run #94 is the required fresh evidence and must pass all three PR checks before this persistence slice is considered validated.


## Home Feedback Persistence — lifecycle validation and final review

| Run | Commit | Result | Evidence |
|---|---|---|---|
| #94 | `6a61ffe7d2e1d40acf850278c44f7d945296cd1c` | CANCELLED | A documentation commit synchronized while the run was active, causing GitHub Actions to supersede/cancel it. No validation conclusion was claimed from this run. |
| #95 | `19dd5e650122dfa64a299c7462b13b96bd0c38b5` | FAILED | Spotless passed; unit-test compilation exposed Kotlin generic inference in the rebind coordinator block. |
| #96 | `4c868e96da42690b28e6b2346082a194eb29ff3c` | FAILED | Spotless passed; the generic type was corrected, then compilation exposed a missing `HomeFeedbackSourceIdentity` import. |
| #97 | `5581767c675ff38930cf7b9fd6b70c89e5271c91` | PASS | [Build & Test #97](https://github.com/beyonderbliss/yomira/actions/runs/52110622790): Spotless, debug unit tests, and SQLDelight migration verification passed. |
| #98 | `f269ce88eeebe2829cd1f1a34e7a2efd4208bbf4` | PASS | [Build & Test #98](https://github.com/beyonderbliss/yomira/actions/runs/52111763148): Spotless, debug unit tests, and SQLDelight migration verification passed on the exact current PR head. |

### Corrections recorded

- Run #95: explicitly typed the coordinator result as `HomeFeedbackLifecycleResult` to prevent the first return branch from narrowing the generic result type.
- Run #96: imported `HomeFeedbackSourceIdentity` from `tachiyomi.domain.source.service`.
- Run #98: added a repository regression test proving that setting preference to `NEUTRAL` preserves the independent `alreadyRead` and `hidden` dimensions.

Run #98 is the current validation authority for PR #11. Run #73 remains an earlier checkpoint only; Runs #93, #95, and #96 are retained as resolved failure history, and Run #94 as a cancelled attempt. The PR head at this checkpoint is `f269ce88eeebe2829cd1f1a34e7a2efd4208bbf4`.

### Review scope and remaining limitation

The final source review rechecked the additive migration, exact-pair LEFT JOIN identity, repository transaction boundaries, extension lifecycle lease, Incognito coordinator ordering, orphan deletion, confirmed Clear All, confirmed rebind, and state-dimension independence. No blocking defect was found.

A focused concurrency test against ExtensionManager's actual install/unload listener is still absent. The implementation uses the same `loadMutex` for the identity lease and extension lifecycle mutations; current tests cover the policy adapter and repository ordering, but do not directly race the real listener against an in-flight feedback transaction. Keep this as a non-blocking test-hardening follow-up rather than claiming it has been tested.

No APK build or Android device test was performed; the consolidated Home batch validation remains deferred.


## Home warm editorial layout — source review checkpoint

| Item | Result |
|---|---|
| Working branch | `feature/home-warm-editorial-ui` |
| Base checkpoint | `fd3bd9c13ce876ad71198b68ff0b5631da303d94` |
| Home Feedback Persistence | PR #11 merged to `main` as `7f67abe34bdfc337d6dfb8102bee9b653cd8d50a` |
| Source review | Completed for HomeTab, Home-only theme, feedback identity adapter, and EN/ID strings |
| Build & Test | Pending on the reconciled PR head |
| APK / Android device test | Not performed; reserved for the consolidated Home batch |

### Review findings and corrections

- Home remains a local presentation layer: Continue Reading uses the existing chapter/manga path, Recently Read routes to History, and New in Your Library routes to Updates. The Picked for You card remains an explicit placeholder; no recommendation engine or Source Health dependency is introduced.
- The Home-only theme reads the parent theme's background luminance to select light/dark palettes. It is scoped inside HomeTab and does not replace the user's global app theme.
- Light-theme sage was darkened to `#64715A` and terracotta to `#945A46`. Against the Home background `#F5F1E9`, the calculated contrast ratios are approximately 4.60:1 and 4.89:1 respectively. White text on those fills is approximately 5.18:1 and 5.68:1.
- The Updates shelf originally keyed LazyRow items by `mangaId`, but its model is chapter-scoped (`UpdatesWithRelations.chapterId`) and can contain multiple chapter rows for one manga. The key now uses `chapterId` to avoid duplicate Compose lazy-item keys.
- `HomeFeedbackTarget` maps `Manga.source` and `Manga.url` to the repository's exact `sourceId` / `remoteUrl` pair. This is identity preparation only; no feedback controls or writes are added to the layout in this slice.
- Existing Home sections and the navigation destinations remain unchanged. No new network requests, metadata matching, ranking, prefetch, or Source Health coupling were introduced.

### Validation boundary

The source review and focused corrections are complete, but the branch has not yet passed a fresh Build & Test run after these edits and after PR #11 was merged. Treat formatting, compilation, unit tests, and SQLDelight migration verification as pending until the reconciled PR head reports success. APK generation and Android runtime behavior remain unverified until the agreed consolidated device-test stage.


### Follow-up validation correction — PR #12

- Build & Test run [#100](https://github.com/beyonderbliss/yomira/actions/runs/52114742901) reached `spotlessCheck` and failed only because the `kotlin.time.Clock` import in `HomeTab.kt` was out of the repository's required import order. Unit tests and SQLDelight migration verification were skipped; this run provides no validation evidence for those tasks.
- Corrected the import order in the next source commit.
- The same review pass aligned the Continue Reading refresh behavior with the Home stale-while-revalidate acceptance criterion: refresh no longer clears the previously displayed item; stale content remains visible while refreshing, and a localized message is shown if refresh fails while a previous item is available.
- Build & Test run [#101](https://github.com/beyonderbliss/yomira/actions/runs/52115033249) passed on exact PR head `99dd6c286977e30ba719bc7c6e6772e857c97940`: `spotlessCheck`, `testDebugUnitTest`, and `verifySqlDelightMigration` all passed. This is the current source-validation authority for PR #12.
- APK build and Android runtime behavior remain pending for the consolidated Home batch.
