# Yomira Collaboration Protocol (YCP)

**Version:** 1.0  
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

## 7. Testing, builds, and automation

Validation must be proportional to the change.

- Prefer focused static checks or targeted tests for narrow changes.
- Run broader tests when the risk or scope warrants them.
- Do not trigger a build, GitHub Actions workflow, release, or other expensive automation merely because a file changed.
- Do not add push-triggered workflows or automatic build behavior without an explicit project need.
- If a required validation cannot be run in the available environment, state exactly what was and was not verified.
- A documentation-only change does not require an application build unless its content or tooling specifically warrants one.

The default is to avoid unnecessary builds and Actions. Nyx may explicitly request a build or broader validation.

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
