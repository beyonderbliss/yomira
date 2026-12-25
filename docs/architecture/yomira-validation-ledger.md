# Yomira Validation Ledger

**Purpose:** One simple reference for deciding which GitHub Actions result matters at each stage.
**Protocol:** Follow [YCP](yomira-collaboration-protocol.md). This document defines validation policy; it is not a live mirror of GitHub Actions.

## The rule

A stage is validated when its required check passes on the exact commit being evaluated.

- Do not require every workflow to be green.
- Ignore runs for unrelated branches, workflows, or older commits.
- A newer commit needs fresh evidence; an older green run does not validate it.
- `cancelled`, `skipped`, or `not run` is not a failure. It is simply not a passing result.
- A failed required check blocks only the stage it validates.
- Do not rerun successful workflows just to make the Actions page look uniformly green.

## Which workflow matters?

| Stage | Required evidence | What it proves |
|---|---|---|
| Public PR / main code validation | **Build & Test** | Formatting, debug unit tests, and SQLDelight migration verification on that PR or main commit. |
| Integration branch | **Yomira Integration Check** | Repository-wide `./gradlew check` on the combined integration commit. |
| Source Health evaluator change | The integration check above. **Yomira Domain Validation** is a focused diagnostic test and is not an additional gate when the integration check already covers the same test. Run it separately only when targeted diagnosis is useful or the integration check cannot be run. |
| Installable Android test build | **Private Development Build** in `yomira-build` | The selected public source ref can produce the privately signed development APK. |
| Device readiness | **Android smoke test** | The APK installs/updates and the tested app behavior works on an actual device. CI alone cannot prove this. |

## Status words

- **PASS** — required workflow completed successfully on the exact commit.
- **RUNNING** — required workflow is still executing.
- **BLOCKED** — required workflow failed on the current commit.
- **PENDING** — required workflow has not produced a result for the current commit.
- **NOT REQUIRED** — workflow is unrelated to the current change or stage.

Never label a stage PASS based on a different branch or an older SHA.

## How to read the current project status

The current status is checked live from GitHub when Nyx asks for a progress update. The status report should contain only:

1. **Current stage** — what we are trying to validate now.
2. **Relevant commit** — branch and short SHA.
3. **Required check** — latest run and its PASS / RUNNING / BLOCKED / PENDING status.
4. **Blocker** — only if a required check failed.
5. **Next action** — one concrete next step.

Do not maintain a second manually edited list of run numbers here. GitHub Actions is the source for run status; this ledger explains which result counts.

## Workflow boundaries

- Public repository validation must not publish signed APKs or expose signing secrets.
- APK signing and private development artifacts belong in `beyonderbliss/yomira-build`.
- A private build is not required for a documentation-only change or for ordinary source validation.
- Device smoke testing is a separate product-readiness check, not another GitHub Actions workflow.
- Do not trigger optional workflows or duplicate runs merely to make every workflow green.

## Current operating sequence

```text
Code change
   |
   v
Public Build & Test (PR / main)
   |
   v
Integration branch
   |
   v
Yomira Integration Check
   |
   +-- focused Domain Validation only when useful
   |
   v
Review and explicit merge decision
   |
   v
Private Development Build (when an APK is needed)
   |
   v
Android smoke test
```

The sequence is conditional, not a requirement to run every step for every change. Documentation-only work uses proportionate review and does not need an application build.
