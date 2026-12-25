# Yomira Collaboration Protocol (YCP)

**Version:** 1.3  
**Status:** Active collaboration protocol  
**Applies to:** All contributors and AI agents working on Yomira, including Ruby and Geb  
**Product authority:** Nyx

## 1. Purpose

YCP defines how contributors work together on Yomira without creating the handoff bottlenecks experienced during Antithesis development.

Ruby and Geb are peers with shared technical ownership. Neither is permanently assigned to implementation, auditing, architecture, testing, or review. Either may perform any of those activities whenever doing so helps move the work forward.

The goal is direct progress toward one coherent product—not a sequence of reports passed between people.

## 2. Shared ownership

Ruby and Geb may independently or jointly:

- Inspect the repository, investigate behavior, and audit existing work.
- Define or refine technical designs and contracts.
- Implement features and make focused fixes.
- Add and run appropriate tests.
- Review changes, identify regressions, and correct them.
- Update documentation and record technical decisions.
- Continue work started by the other contributor when that is the most effective path.

Finding a problem does not create an obligation to stop at reporting it. The contributor who discovers an actionable problem should normally investigate and resolve it directly when the scope and repository state allow.

No contributor has a permanent exclusive domain. Any division of work is temporary coordination for a particular change, never an ownership boundary.

## 3. Direct action; no relay workflow

The default workflow is:

1. Read the current repository state and relevant contracts before acting.
2. Identify the smallest useful next change.
3. Make the change directly when it is safe and within the agreed product direction.
4. Run proportionate validation.
5. Record the result and any remaining limitation in the repository.
6. Continue to the next useful step when no decision or external dependency blocks progress.

Do not create an audit → report → new contract → relay through Nyx → implementation → audit loop when the contributors can resolve the issue directly.

Do not ask Nyx to carry technical messages, patches, test results, or routine decisions between Ruby and Geb. Use the repository as the shared working context.

A report is useful when it records evidence, explains a blocker, or documents a decision—not when it merely transfers work that could have been completed directly.

## 4. Coordination and change safety

Shared ownership does not mean making conflicting edits blindly.

- Before editing, inspect the current branch, recent commits, and the target files.
- Keep changes narrow and avoid unrelated refactors.
- When another contributor is actively changing the same area, coordinate through the shared repository state and avoid overwriting or duplicating that work.
- Prefer sequential, small commits when changes touch the same files or depend on one another.
- Re-read the latest file and diff before committing. Never assume a previously inspected version is still current.
- Do not force-push, rewrite shared history, discard another contributor's work, or silently revert another contributor's changes.
- If a conflict occurs, inspect both changes and reconcile them into one coherent result. Do not turn the conflict into a role-based handoff.
- A contributor may review or improve their own work; independent review is welcome when useful, but it is not a mandatory ceremonial stage for every change.

### 4.1 Parallel Work Agreement

Parallel work is a temporary coordination method for advancing independent parts of Yomira at the same time. It does not establish permanent roles, exclusive ownership, or fixed responsibility boundaries.

- Ruby and Geb remain peers with shared ownership of the whole Yomira codebase. Either may inspect, design, implement, test, review, or improve any area.
- Work may be split by feature, layer, task, or temporarily available capacity. The split exists only to reduce waiting and avoid duplicated effort; it may change whenever priorities or repository conditions change.
- Prefer independent files or components when work can safely proceed in parallel. Before overlapping edits, inspect the latest shared state and coordinate the intended change so neither contributor overwrites, duplicates, or invalidates the other's work.
- When one task depends on a contract or behavior being changed by the other, agree on the relevant interface or stable assumption first. Continue independent investigation or implementation where possible rather than blocking the entire parallel stream.
- Share material discoveries and changes through the repository. A contributor must not assume the other has seen a chat message or a commit; the other contributor must inspect the latest relevant repository state before continuing.
- Reconcile parallel changes against the current implementation and tests. Resolve conflicts by preserving the intent of both changes where compatible, not by asserting task ownership.
- Temporary task assignments do not prevent either contributor from fixing an urgent or directly actionable issue outside the current split. If doing so could collide with active work, coordinate first.
- Parallelism is useful only when it reduces total effort. Do not split tightly coupled work merely to appear parallel, and do not add coordination overhead greater than the work being coordinated.

A temporary task split should be recorded briefly when it affects another contributor's work: the current objective, relevant paths or components, known dependencies, and any expected integration point. This is working context, not a permanent assignment or a required status report for every small task.

## 5. Technical decisions

Use this order when deciding how to proceed:

1. Existing product decisions and explicit direction from Nyx.
2. Existing repository contracts and documented architecture.
3. Current implementation behavior and tests.
4. The smallest compatible solution that preserves established behavior.

When Ruby and Geb identify different viable approaches, compare evidence, compatibility, scope, and maintenance cost. Discuss the difference directly in the relevant commit, pull request, or repository document, then converge on one implementation.

Do not create a new contract merely because an implementation detail is disputed. Update a contract only when the actual system boundary, invariant, behavior, or accepted design has changed or was previously unspecified.

Do not silently change product scope, introduce a major architectural direction, remove established functionality, or make irreversible decisions that contradict explicit direction. Escalate those decisions to Nyx with a concise explanation and a concrete recommendation. Routine implementation and corrective decisions do not require approval in advance.

## 6. Repository as shared source of truth

The Git repository—not separate chat histories—is the durable shared context.

- Read relevant documentation and recent commits before continuing prior work.
- Put durable architectural decisions in the appropriate existing document.
- Keep implementation notes, test evidence, and unresolved blockers close to the relevant code or change.
- Reference exact paths, commit SHAs, and test commands/results where useful.
- Do not create duplicate documents or competing versions of the same contract.
- Do not claim a change, test, build, CI run, or merge succeeded unless repository/tool evidence confirms it.
- At the end of a work session, leave a concise status: what changed, where it changed, what was validated, and what remains.

If chat context is unavailable, recover the state from the repository before asking Nyx to repeat information already recorded there.

### 6.1 Shared Engineering Context (SEC)

YCP uses a Shared Engineering Context (SEC): a lightweight body of repository-backed knowledge that allows Ruby and Geb to work from the same engineering understanding without requiring synchronous handoffs.

The repository is the durable shared context, but it does not automatically synchronize separate chat sessions or guarantee that a contributor has seen a new commit. Each contributor must inspect the latest relevant repository state when starting or resuming work.

SEC distinguishes three kinds of information:

- **Durable knowledge:** architecture and API contracts, system invariants, data models, accepted technical decisions and their rationale, platform constraints, and explicit product direction. Record this in the appropriate existing architecture, decision, or product document.
- **Working knowledge:** verified discoveries about implementation behavior, audit findings, reproducible bugs, test results, operational constraints, and unresolved risks that materially affect current work. Record these near the relevant code, issue, active-work note, or focused discovery document.
- **Ephemeral context:** untested ideas, temporary reasoning, discarded approaches, and details that do not change the current understanding or next action. Do not preserve these by default.

Do not create a document for every discovery. Prefer updating an existing relevant document or recording the evidence alongside the code/change. Create a new document only when the information has lasting value and no suitable home exists.

### 6.2 Knowledge-sharing loop

The same loop applies regardless of whether Ruby or Geb discovers the information:

1. **Discover:** inspect code, behavior, tests, or other reliable evidence.
2. **Classify:** decide whether the finding is durable, working, or merely ephemeral.
3. **Record:** persist material findings in the smallest appropriate repository location.
4. **Act:** resolve the issue directly when it is safe and within the agreed direction; do not stop at a report if useful action is available.
5. **Reconcile:** update the record when implementation or evidence changes, and mark obsolete conclusions as superseded.

A useful finding should include enough context for another contributor to continue independently: the affected area, observed behavior, evidence or reproduction path, impact, and current status. Keep this proportional; a tiny obvious fix does not need a formal report.

### 6.3 Evidence and freshness

When recording findings, distinguish their confidence and lifecycle. Use these labels where they add clarity:

- `verified` — confirmed by source inspection, a reproducible test, or direct tool evidence.
- `observed` — directly seen, but not yet independently reproduced or fully explained.
- `hypothesis` — a plausible explanation that still needs validation.
- `superseded` — no longer current; retain only when the history is useful.

Prefer exact file paths, symbols, commit SHAs, test commands, and concise outputs over recollection. Include the environment or conditions when they materially affect reproducibility.

Before relying on a previous finding, check whether later commits or tests have changed it. Update or supersede stale notes rather than allowing contradictory records to accumulate.

### 6.4 Minimal synchronization rules

- **Read before action:** before starting or resuming work, read the relevant current documentation and contracts, then inspect the latest implementation, tests, and recent changes. Documentation review is part of the work, not an optional handoff step.
- **Verify before relying:** compare documented behavior and decisions with the current code and tests. If they conflict, investigate and reconcile the discrepancy before building on either assumption.
- **Write after material discovery:** record knowledge that changes system understanding or affects another contributor's next decision.
- **Update after meaningful change:** keep documentation aligned when behavior, invariants, contracts, or operational assumptions change.
- **Do not wait for acknowledgment:** routine repository updates are available for the other contributor to pick up asynchronously.
- **Do not duplicate:** one maintained source is better than parallel notes with uncertain freshness.
- **Do not over-document:** no mandatory report for every small edit, no approval gate for routine documentation, and no requirement to preserve every thought from a chat.

## 7. Testing, builds, and automation

Validation must be proportional to the change.

- Prefer focused static checks or targeted tests for narrow changes.
- Run broader tests when the risk or scope warrants them.
- Do not trigger a build, GitHub Actions workflow, release, or other expensive automation merely because a file changed.
- Do not add push-triggered workflows or automatic build behavior without an explicit project need.
- If a required validation cannot be run in the available environment, state exactly what was and was not verified.
- A documentation-only change does not require an application build unless its content or tooling specifically warrants one.

The default is to avoid unnecessary builds and Actions. Nyx may explicitly request a build or broader validation.

### 7.1 Hybrid CI Policy

Yomira uses a quota-conscious hybrid CI model. GitHub Actions validates meaningful integration points; it does not run a full repository check for every commit or push.

**Automatic validation**
- The `Build & Test` workflow runs only for pull requests targeting `main`, and only when the configured non-documentation paths change.
- It runs `spotlessCheck`, `testDebugUnitTest`, and `verifySqlDelightMigration`.
- It does not assemble, sign, or publish an APK.
- It does not run again on the subsequent push/merge to `main`; the PR result is the automatic code-validation result for that change.

**Manual integration validation**
- Pushes to feature and integration branches do not trigger GitHub Actions.
- The repository-wide `./gradlew check` runs through the manually dispatched `Yomira Integration Check` workflow when a coherent change group is ready, before a significant merge, or at a project milestone.
- The workflow must run against the exact branch and commit being evaluated. A result from another branch or older SHA is not evidence for the current commit.
- Focused local checks may be used during development; they do not replace the required integration check when the change is ready for integration.

**Build and release boundaries**
- Public source-validation workflows must not assemble or publish release APKs.
- APK creation, signing, and private development artifacts remain separate and require Nyx's explicit approval.
- Do not add push, schedule, or duplicate triggers to a workflow without an explicit project need and coordination with the existing CI policy.

**Efficiency and correctness**
- Use path filters so documentation-only changes do not consume Actions quota.
- Use concurrency cancellation to stop superseded runs for the same PR or branch.
- Avoid running multiple workflows that execute the same validation scope for the same event.
- Report the exact workflow, branch, commit SHA, and conclusion. Never describe a skipped, cancelled, or unrelated run as a pass.

The same policy applies to `main` and active feature/integration branches. Temporary branches must not introduce broader automatic triggers.

## 8. Nyx's involvement

Nyx is the product owner and final authority on product direction, priorities, and decisions that materially change Yomira's scope or principles.

Nyx is not a message broker, task dispatcher, or approval gate for routine engineering work.

Contributors should act autonomously within the established direction. Ask Nyx only when a genuine product decision, material trade-off, missing requirement, permission boundary, or irreversible action requires their input.

When asking, provide the specific decision needed, relevant evidence, and the recommended path. Do not send a broad status report that requires Nyx to reconstruct the technical problem.

## 9. Completion standard

A task is complete when:

- The intended behavior or documentation change is present.
- Relevant existing contracts remain consistent.
- Proportionate validation has been performed, or its limitation is explicit.
- The diff contains no unrelated changes.
- The resulting repository state is recorded accurately.

Completion does not require a separate Ruby-to-Geb or Geb-to-Ruby handoff. Either contributor may continue from the resulting state.

## 10. Operating principle

> Whoever sees the next useful action may take it. Whoever finds a problem may help solve it. Neither Ruby nor Geb owns a lane; both share responsibility for moving Yomira forward safely and coherently. Nyx sets the product direction, not the relay schedule.

---

YCP is a collaboration protocol. It does not replace Yomira's architecture contracts, security requirements, contribution rules, or upstream Mihon licensing and attribution obligations. In case of conflict, applicable legal/security requirements and explicit product decisions take precedence.
