# Yomira Product Context and Roadmap

**Document status:** Initial shared-context contribution from Ruby  
**Context revision:** 1.0  
**Product authority:** Nyx  
**Repository branch at creation:** `feature/source-health-p0-1-event-foundation`  
**Purpose:** Preserve product intent, accumulated planning, constraints, and the reasoning behind Yomira's direction so contributors can continue without depending on separate chat histories.

> This document records Ruby's accumulated understanding. It is not a claim that every described capability is implemented or that every proposed design has been approved. Explicit user decisions, current repository contracts, implementation evidence, and proposals are distinguished below. Nyx's explicit decisions take precedence.

## 1. Product identity and intent

### 1.1 What Yomira is

Yomira is a private, personal-use Android manga reader and intelligence project derived from the Mihon codebase.

The intention is not to ship a generic Mihon fork with an AI chat panel attached. Yomira should develop its own coherent product identity: a reader that understands and helps maintain the user's personal reading environment.

The name **Yomira** is selected. It is an intentionally coined identity whose meaning can be shaped by the product rather than relying on a pre-existing etymology.

### 1.2 Product direction

Yomira should progressively grow from a dependable reader into a personal manga-reading companion. Its intelligence should help answer questions such as:

- What manga might I want to read next, based on my actual interests?
- Where can I find a requested title?
- If a source or extension stops working, what exactly failed?
- Is the problem local, network-related, extension-related, repository-related, or specific to the source operation?
- Is there a trustworthy alternative for the same manga, and can reading continue without losing progress?
- Which titles in my library have new chapters, and which updates deserve my attention?

The reader remains the foundation. Intelligence must improve the reading experience without making basic reading dependent on AI, a cloud account, a paid API, or network availability.

## 2. Product boundaries and explicit constraints

The following are treated as established direction unless Nyx explicitly changes them:

1. **Reader stability:** preserve Mihon's proven reader and core behavior while Yomira capabilities are added incrementally.
2. **Tool, not content provider:** Yomira provides the application and its tools. It does not host, bundle, distribute, or supply manga chapters or images. Content access remains the responsibility of the user and the sources they choose.
3. **No bundled third-party extension APKs or source catalogs:** Yomira must not become a distributor of third-party extension packages or an unreviewed source catalog.
4. **User-mediated extension installation:** source discovery and maintenance must account for the fact that finding an alternative source does not itself install its extension. Yomira may diagnose, identify, explain, and guide the user toward a compatible alternative; it must not pretend an extension is installed or silently bypass Android's package-installation and user-consent boundaries.
5. **Local-first intelligence:** essential observation, diagnosis, and useful recommendation behavior should work locally.
6. **No mandatory paid AI:** Yomira must remain useful without a paid AI provider, API key, or cloud AI service. AI is optional assistance, not a runtime dependency for the reader or deterministic diagnostics.
7. **Privacy:** personal reading data should remain local by default. Optional remote AI, if introduced, must receive only the minimum metadata needed for the specific task and must not receive manga content, page images, credentials, cookies, or unrestricted private URLs.
8. **Incognito respect:** incognito activity must not be used to infer taste, reading preferences, or personalization signals.
9. **Build discipline:** GitHub Actions must not become the primary build workflow by default. Do not trigger builds or workflows for every documentation or code change; use proportionate validation and explicit build requests.
10. **Personal-use scope:** the current product is intended for the user's private use. Public distribution, hosting content, and operating a third-party extension marketplace are not part of the established direction.

## 3. Core capability areas

The following capability areas describe the product direction. Their presence here does not mean they are implemented.

### 3.1 Reader and library foundation

Preserve the core reading experience and use existing Mihon data where practical, including:

- Library titles and manga metadata.
- Favorites, categories, and user organization.
- Chapter read state, bookmarks, and reading progress.
- Notes or other user-maintained metadata where available.
- Relevant reading history and aggregate behavior, subject to privacy and incognito rules.

**Architectural direction:** Yomira intelligence should consume existing Mihon data through narrow, preferably read-only boundaries. Avoid destabilizing the reader or coupling intelligence features directly to core reader internals without a demonstrated need.

### 3.2 Personal library intelligence

Build a local understanding of the user's interests from permitted signals, potentially including:

- Explicit signals: favorites, categories, bookmarks, notes, and direct user feedback.
- Behavioral signals: reading completion, progress, repeated engagement, and reading patterns where available and appropriate.
- Content signals: genres, tags, authors, artists, themes, and other reliable manga metadata.

The profile should distinguish explicit preference from inferred preference. Inferences should be explainable, revisable, and never treated as certain facts about the user.

**Proposed direction:** maintain Yomira-owned profile and ranking data separately from Mihon's core database. Provide a way to rebuild or clear derived profile data. The exact schema and weighting model remain implementation/design decisions.

### 3.3 Discovery and recommendations

Planned user-facing capabilities include:

- Search for a manga from a natural-language or title-based request.
- Find a requested title across sources available to the installed environment.
- Recommend titles with similar genres or themes and useful quality/rating signals where reliable metadata exists.
- Identify popular or currently discussed titles as a separate discovery signal, not as a substitute for personal relevance.
- Explain why a title is recommended, distinguishing metadata matches from personal taste inference.
- Build a personal discovery surface informed by the user's library and reading interests.

Recommendations should have a useful local baseline. Optional AI may improve semantic matching, query interpretation, or explanations, but should not be required for basic ranking or library intelligence.

### 3.4 Update awareness and notifications

Yomira should help the user notice new chapters for titles they follow.

The intended experience includes:

- Detecting newly available chapters through the existing source/update mechanisms where possible.
- Presenting relevant updates without flooding the user.
- Respecting source availability, update failures, and scheduling constraints.
- Separating "no new chapter" from "the source could not be checked."
- Avoiding duplicate or misleading notifications when a source is degraded or inaccessible.

This area should integrate with existing Mihon update behavior rather than replacing it without evidence that replacement is necessary.

### 3.5 Source Caretaker

Source maintenance is a major differentiating capability, not merely a generic error screen.

It should help maintain the user's ability to find and read titles when repositories, extensions, or individual source operations become unreliable.

Expected capabilities:

- Observe extension loading and compatibility outcomes.
- Observe repository retrieval, parsing, and trust-related failures.
- Diagnose failures in search, manga details, chapter lists, page lists, image URL resolution, image downloads, cache operations, and image decoding.
- Distinguish source failure from network restrictions, rate limits, challenge responses, extension failures, and local cache/reader problems.
- Track evidence per source, operation, and observed network context rather than reducing everything to one global healthy/broken flag.
- Find alternative sources for the same title when appropriate.
- Validate manga identity and compare chapter lists before proposing a switch.
- Explain what the user needs to install or change when an alternative requires a different extension.
- Preserve the original source and reading progress until the user approves a validated migration.

Source Caretaker must not equate one HTTP error with a dead source, bypass access controls, silently change VPN/DNS settings, distribute third-party extension APKs, or migrate a title based only on a matching title string.

The detailed technical baseline is defined in [Source Health Contract](../architecture/source-health-contract.md). That contract is normative for the Source Health implementation and takes precedence over any high-level shorthand in this document.

## 4. Architectural direction

The accumulated design direction is a layered, additive architecture:

1. **Mihon reader/core:** continue to own established reading, library, extension, source, cache, and update behavior unless a specific limitation justifies a narrow change.
2. **Yomira data/observation layer:** collect sanitized, local evidence through explicit boundaries without taking ownership of Mihon's pipelines.
3. **Yomira intelligence layer:** derive local taste profiles, ranking signals, discovery results, and source-health assessments from permitted data.
4. **Optional AI assistance:** assist with semantic interpretation, metadata matching, or explanations. It must not override deterministic evidence, become the sole authority for source health, or authorize migration.
5. **User-facing Yomira experience:** surface recommendations, diagnosis, source alternatives, and update awareness in a coherent product UI.

### 4.1 Data ownership and boundaries

- Prefer read-only access to Mihon-owned data for intelligence features.
- Keep Yomira-derived profiles, observations, assessments, and other new state in clearly owned Yomira structures.
- Do not duplicate core Mihon state without a clear reason.
- Do not let a recommendation or observation subsystem mutate reader state as a side effect.
- Keep observation, assessment, and recovery action separate.
- Keep deterministic classification separate from AI-generated explanations.

### 4.2 Source Health principles already specified

The current Source Health contract establishes these invariants:

- An observation is immutable evidence of one operation attempt; an assessment is a revisable interpretation.
- Health is scoped to a source-operation pair and observed network context.
- One timeout, HTTP 403, HTTP 404, HTTP 429, DNS error, empty result, or image decode error is not by itself proof that a source is broken.
- Cache success is not live network success.
- Local cache or image-processing failures must not lower remote source health.
- Retry attempts remain individually visible.
- Migration requires alternative identity validation, chapter-list comparison, and explicit user approval.
- The core reader must remain functional without AI or cloud services.

See [Source Health Contract](../architecture/source-health-contract.md), especially its observation, assessment, migration, privacy, integration, acceptance, and phase sections.

## 5. Roadmap as currently understood

This is a product-level sequence, not a replacement for implementation task tracking. Exact phase completion must be read from the current branch, code, tests, and active implementation notes.

### Foundation — understand and protect the inherited reader

- Audit the existing Mihon library/database model.
- Understand extension installation, repository, and source lifecycles.
- Map the chapter update and notification pipeline.
- Map reader, page-loader, and cache boundaries.
- Establish Yomira-owned extension points without destabilizing existing behavior.

### Intelligence foundation — local data and observation

- Establish the boundaries for reading Mihon data safely.
- Add Yomira-owned local state for intelligence features where needed.
- Build the Source Health observation foundation.
- Persist sanitized local events and provide user-controlled clearing.
- Add deterministic health assessment and evidence/freshness handling.

### Source Caretaker

- Assess extension and repository health/trust.
- Diagnose source-operation failures with network and local context.
- Discover alternative sources.
- Match manga identity and compare chapter structures.
- Guide user-mediated extension installation where necessary.
- Offer validated, user-approved migration while preserving reading continuity.

The Source Health contract currently describes implementation phases P0 (Observation foundation), P1 (Health assessment), P2 (Source Caretaker), and P3 (Recovery orchestration). These are the controlling technical phases for that subsystem.

### Personal library intelligence

- Derive local taste signals from permitted library and reading data.
- Separate explicit preferences from inferred interests.
- Rank and explain recommendations locally.
- Add optional semantic/AI assistance without making it mandatory.
- Build the personalized library/discovery experience.

### Discovery and ongoing engagement

- Natural-language manga discovery.
- Similar-title and quality-aware recommendations.
- Popular/trending discovery as a distinct signal.
- New-chapter awareness and useful notifications.
- Continuous source/repository maintenance and actionable replacement guidance.

The order between personal library intelligence and some discovery features may be adjusted as dependencies become clearer. Reader stability, local-first operation, and Source Health evidence quality remain foundational constraints.

## 6. Explicit decisions versus proposals

To avoid turning an earlier assistant suggestion into an accidental product requirement:

### Established direction from Nyx

- The project is named Yomira.
- It is a private personal-use manga reader/intelligence project derived from Mihon, not simply a generic Mihon-plus-AI fork.
- Preserve the stable reader/core.
- Yomira provides tools, not manga content.
- Do not bundle third-party extension APKs or source catalogs.
- Source maintenance must account for alternatives that require extension installation.
- AI must not be mandatory or require a paid provider.
- Avoid making GitHub Actions the primary build system or triggering unnecessary builds.
- Source maintenance, alternative discovery, recommendations, library personalization, and update awareness are intended product capabilities.

### Architectural direction proposed from accumulated planning

These are design directions to validate against code and contracts, not immutable product decisions:

- Read Mihon-owned data through narrow read-only access.
- Store Yomira-derived intelligence state separately.
- Build local preference/ranking behavior before depending on remote AI.
- Keep AI optional and limited to tasks where it adds measurable value.
- Integrate with existing reader, extension, cache, and update pipelines instead of replacing them wholesale.

### Details still requiring implementation evidence or a deliberate decision

- Exact local preference model, feature weights, and ranking algorithm.
- Exact Yomira database schema and migration strategy.
- Exact AI provider/model strategy, if any; no provider should be assumed mandatory.
- Exact source-repository trust policy and replacement criteria.
- Exact UI placement and interaction model for each intelligence capability.
- Exact notification ranking, batching, and scheduling behavior.
- Public release/distribution policy beyond the currently private personal-use scope.

## 7. Current implementation context

At the time this document was written:

- The active working branch known to Ruby is `feature/source-health-p0-1-event-foundation`.
- The repository contains `docs/architecture/source-health-contract.md`, a detailed architecture baseline for Source Health, including operation taxonomy, event semantics, failure classes, network context, health assessment, migration gates, privacy, integration boundaries, acceptance criteria, and phases P0–P3.
- The Source Health contract explicitly labels itself as a specification and does not claim all runtime components are implemented.
- The current collaboration protocol is YCP 1.1 and defines shared ownership and Shared Engineering Context.
- Recent work in the ongoing development conversation has progressed through the Observation Foundation work, including event foundation, local event storage, observation service, P0.5 work, and an observation coverage audit. The precise completion state of individual substeps must be verified against the latest commits and code before further implementation; this document does not certify their completion.
- No application build or GitHub Actions run is implied by this context document.

## 8. How contributors should extend this context

- Read this document together with YCP and the relevant architecture contracts before making product-level assumptions.
- Preserve the distinction between a user decision, a repository-verified fact, an observed behavior, and a proposal.
- Add durable discoveries to the most relevant existing section or contract; do not create parallel roadmaps for the same capability.
- When Geb contributes an independent understanding, append a clearly attributed section rather than replacing Ruby's notes. Record differences as differences; do not silently merge conflicting assumptions.
- After both perspectives are recorded, reconcile them against Nyx's explicit decisions, current code, tests, and existing contracts. Update this document into one coherent shared product context.
- Update the roadmap when priorities or dependencies materially change. Do not treat roadmap headings as permission to start unrelated work.

---

**End of Ruby's initial context contribution.**


---

# Geb's Independent Product and Engineering Context

**Contributor:** Geb  
**Context revision:** 1.0  
**Repository branch inspected:** `feature/source-health-p0-1-event-foundation`  
**Comparison baseline:** `main` at `431721f86dada68cb171b9378f51d62cbdf770f9`  
**Purpose:** Add Geb's independently accumulated product and engineering knowledge. This section supplements Ruby's contribution; it does not replace or silently reconcile it.

> Evidence labels used below: **VERIFIED** means directly confirmed in repository files or Git history; **OBSERVED** means directly visible in current implementation but not necessarily validated by runtime tests; **HYPOTHESIS** means plausible but unverified; **RECOMMENDATION** means proposed next action. Nyx's explicit product decisions remain authoritative.

## G.1 Product understanding from Geb's perspective

### VERIFIED — product foundation

- Yomira is being developed as a personal Android manga reader derived from Mihon, not as a greenfield reader.
- The intended strategy is evolutionary: preserve the inherited reader/library/source machinery where it works, then add Yomira-owned capabilities at narrow boundaries.
- The product's value should come from making the user's reading environment easier to maintain and understand, not from adding AI for its own sake.
- The name Yomira is selected.
- The source repository is intentionally public. This is a source-code visibility decision, not an instruction to publish installable APKs.
- Nyx has discussed keeping source code and private build artifacts in separate repositories. The intended arrangement is a public source repository and a separate private binary/build repository. The latter is a planning decision in this context; its creation and end-to-end publishing flow are not verified here.

### OBSERVATION — the reader must remain the product, not become a passenger

Yomira's intelligence, diagnostics, network tooling, and automation should be subordinate to the core reading experience. The user must still be able to open the library, read downloaded chapters, and use ordinary reader functions when optional intelligence, remote services, VPN services, or source diagnosis are unavailable.

A feature that makes the reader slower, less reliable, or dependent on a network service needs a measurable benefit before it is accepted.

### RECOMMENDATION — separate product availability from source availability

The product should distinguish at least:
- The reader/application is available.
- An installed extension can be loaded.
- An extension repository can be reached and trusted.
- A particular source operation succeeds.
- A source is reachable under the current network context.
- A chapter or image is available locally from cache.

These are different states. A single “online/offline” or “source healthy/broken” indicator would erase useful distinctions.

## G.2 Architecture and implementation knowledge

### VERIFIED — inherited Android application structure

The repository remains a Mihon-derived multi-module Android/Kotlin application. Existing reader, extension, source, cache, database, and update paths are already substantial and interconnected. The safest extension strategy is additive integration at stable boundaries, not replacement of those subsystems.

The Source Health branch introduces a Yomira-owned domain/data/application slice:

- Domain types under `domain/.../source/health`, including `SourceHealthEvent`, `SourceObservation`, `SourceOperation`, failure classes, outcomes, cache context, and network context.
- SQLDelight persistence under `data/src/main/sqldelight/tachiyomi/data/source_health_event.sq`, with migration `23.sqm`.
- Data mapping and repository implementation under `data/.../source/health`.
- Application observation service and Android network-context provider under `app/.../source/health`.
- Reader integration in `HttpPageLoader`, `ChapterCache`, `ReaderViewModel`, and the pager/webtoon page holders.
- Startup initialization invokes local observation retention pruning.

The branch comparison against `main` reports 25 commits ahead and no commits behind. Its current diff includes 25 changed files, among them the Source Health foundation, YCP 1.1, and this product-context document. This is a branch comparison, not evidence that the work has been merged or built.

### OBSERVED — current Source Health foundation

The inspected branch contains:
- An immutable event model with event and correlation identifiers, source/extension identity, operation, timestamp, duration, outcome, failure class, HTTP status, exception type, network context, cache context, attempt number, and origin.
- A best-effort observation service. Persistence/context errors are swallowed so diagnostics should not break normal reader operations; coroutine cancellation is deliberately rethrown.
- Device-level network context including transport, VPN-active state, validated-network state, and configured DoH provider.
- Local SQLDelight event persistence, recent-event retrieval, clear-all support, and pruning after 30 days or beyond 10,000 retained events.
- Reader instrumentation for page-list retrieval, image download/cache operations, and image stream/decode failures.
- A branch-level schema migration numbered 23.

These are source-inspection findings. They do not certify runtime correctness, complete operation coverage, or successful build/test execution.

### OBSERVED — implementation coverage is not yet the full contract

The contract describes a broader observation surface than the current branch diff demonstrates. The inspected changes add reader/page-loader/cache observation, but the branch diff does not show equivalent instrumentation for all of:
- Extension loading.
- Repository retrieval/parsing/trust.
- Manga search.
- Manga details.
- Chapter-list retrieval.
- Every custom HTTP client used by extensions.

The operation enum already contains several of these operation identifiers. An enum entry is not proof that a corresponding runtime observation point exists.

### VERIFIED — build identity work exists on a separate branch

A separate branch, `feature/yomira-continuous-development`, is three commits ahead of `main` and contains:
- The custom application ID change from `app.mihon` to `app.yomira`.
- A debug suffix `.dev`, making the debug application ID `app.yomira.dev`.
- A manually triggered Yomira development workflow and development documentation.

The Source Health branch still has `applicationId = "app.mihon"`. The two branches are independent siblings from the same main baseline; neither branch currently includes the other's changes. This means package identity and build automation must be reconciled during integration rather than assuming either branch already contains the complete combined state.

## G.3 Additional product plans known to Geb

These plans arose in direct product discussions with Nyx but are not yet fully represented in Ruby's product-context contribution.

### OBSERVED — app-scoped VPN integration

Nyx and Geb discussed an implementation involving:
- VPN functionality scoped to Yomira rather than routing the entire device's traffic.
- OpenVPN as the VPN technology/integration direction.
- VPN Gate as a potential source of community-operated VPN endpoints.
- Automatic selection/rotation of VPN endpoints as a convenience goal.

This is product planning, not an implemented feature. The current Source Health contract explicitly says that diagnostics must not automatically enable/configure VPN or DNS, and that network tests/changes remain user-controlled. That constraint is important and must not be silently ignored.

### RECOMMENDATION — reconcile VPN automation as two separate concerns

Do not combine diagnostic observation with network control:

1. **Source Health observation** records the network context and compares results. It must never silently change the user's network.
2. **Yomira VPN feature**, if Nyx confirms the intended automation, is a separate, explicit user-configured capability. It may offer an opt-in policy for Yomira-scoped routing and endpoint selection/rotation, with visible connection state, user override, a clear off switch, and no claim that a request used a VPN unless routing is actually verified.

Automatic selection is not the same as silently connecting. The product must define whether automation may only recommend an endpoint, may connect after prior opt-in, or must ask each time. This is a product/security decision still requiring a precise contract.

### HYPOTHESIS — VPN Gate endpoint quality is a material operational risk

Community VPN endpoints can vary in availability, latency, throughput, geography, and trust. A rotation mechanism that optimizes only for “connection succeeded” may select slow or unreliable endpoints, trigger source rate limits, or create confusing changes in source availability.

### RECOMMENDATION — treat endpoint selection as a measured, user-controlled subsystem

If implemented, endpoint selection should consider freshness of endpoint data, connection success, latency, stability, and user-selected constraints. Do not equate a VPN endpoint's advertised location with guaranteed egress location or a successful tunnel with successful access to a manga source. Keep endpoint data and connection credentials out of diagnostic event records.

## G.4 Repository, build, and distribution strategy

### VERIFIED — current repository state

At inspection time:
- `main` is the repository default branch and contains the Source Health Contract v1.0 commit.
- `feature/source-health-p0-1-event-foundation` is 25 commits ahead of `main`, with the observation foundation and shared-context documentation.
- `feature/yomira-continuous-development` is 3 commits ahead of `main`, with the custom app identity and manually triggered development build workflow.
- No merge of either feature branch is implied by these facts.

### RECOMMENDATION — keep source and binary access separate

A public source repository can coexist with private APK distribution. The public repository should contain source, documentation, and build definitions; the private repository should receive installable build outputs if Nyx wants binaries restricted.

Do not upload Yomira APKs as public Actions artifacts in the source repository if the intent is private binary distribution. A public repository's workflow artifacts should be treated as publicly accessible to users with repository read access. The publishing workflow must target the private binary repository and use a narrowly scoped secret/token. Signing material must remain in encrypted secrets, never in source control.

### OBSERVED — update-safe installation has identity constraints

For Android to install a new APK as an update while preserving app-private data, the package/application ID and signing certificate must match, and the incoming version code must not be lower than the installed version. Changing the application ID creates a separate Android app identity; it does not migrate Mihon's private app data automatically. A backup/migration path is therefore needed before the first switch from the Mihon package identity to Yomira.

The stable signing key must be retained across development builds. Losing or changing it prevents in-place updates signed by the previous key.

### RECOMMENDATION — integrate build work after branch reconciliation

Before treating the development pipeline as ready:
- Reconcile `app.yomira` with the Source Health branch rather than allowing the debug workflow to build the old `app.mihon` identity.
- Ensure debug and release identities are intentional and documented.
- Store signing keys and passwords only in repository/environment secrets.
- Publish APK artifacts only to the private build repository if binary privacy is required.
- Include commit SHA, build ID, variant, and ABI in build metadata so observation reports can identify the exact APK under test.
- Keep Actions manually triggered or otherwise narrowly scoped; documentation-only and routine changes should not cause unnecessary builds.
- Verify update installation on the actual Android device before claiming data-preserving updates work.

## G.5 Priorities from Geb's perspective

The following sequence is recommended to reduce rework and protect the reader.

### Priority 0 — establish one coherent integration baseline
- Reconcile the two active feature branches and preserve both contributors' work.
- Confirm the package/application ID and debug/release identity.
- Confirm schema migration ordering and branch compatibility.
- Keep YCP 1.1 and product context in the integrated baseline.
- Do not trigger an app build solely to merge documentation; use focused static checks where appropriate.

### Priority 1 — complete and verify the Observation Foundation
- Audit each event field against the Source Health Contract.
- Verify best-effort observation cannot alter reader outcomes or cancellation behavior.
- Verify correlation IDs connect page-list, image URL, download, cache, and decode stages where they belong to one logical read.
- Ensure cache outcomes never masquerade as live network success.
- Add focused tests for event mapping, retention, failure classification inputs, cancellation, and persistence failure.
- Confirm user-accessible diagnostic-data clearing before treating the privacy requirement as complete.

### Priority 2 — expand observation coverage
- Add extension/repository/source-operation boundaries in a way that covers custom extension clients without replacing Mihon's network stack.
- Distinguish extension/repository health from website/source health.
- Instrument image response-body consumption separately from local cache-write failure.
- Avoid double-counting events when multiple wrappers observe the same operation.

### Priority 3 — build deterministic health assessment
- Use operation- and network-context-scoped evidence.
- Add confidence, freshness, and explicit unknown states.
- Keep observed facts separate from possible causes.
- Do not let one HTTP status, timeout, or DNS failure mark a source dead.

### Priority 4 — integrate user-controlled recovery and optional network tools
- Source alternatives must be validated by manga identity and chapter structure before migration is offered.
- Preserve original source/progress until explicit approval.
- Design the OpenVPN/VPN Gate feature separately from the Source Health classifier.
- Make any automatic VPN behavior opt-in and transparent, subject to Nyx's final product decision.

### Priority 5 — personal library intelligence and discovery
- Start with local, explainable signals.
- Separate explicit preference from inferred preference.
- Exclude incognito activity.
- Keep optional AI behind narrow interfaces and do not send manga content, credentials, cookies, or unrestricted private URLs.

## G.6 Findings and discrepancies to reconcile with Ruby's context

1. **Public source vs private product distribution — clarification needed.** Ruby's context describes Yomira as a private personal-use project and says public distribution is not established. Nyx has explicitly selected a public source repository and discussed a separate private binary repository. These statements are compatible if “private” describes intended use/binary distribution rather than source visibility. The document should state that distinction explicitly.

2. **VPN automation — an unrecorded product discussion and a contract boundary.** Geb has context that Nyx discussed app-scoped OpenVPN integration and automated VPN Gate endpoint selection/rotation. Ruby's context and the Source Health Contract correctly prohibit diagnostics from changing VPN/DNS automatically. The product should record the VPN feature as a separate proposal and define its opt-in/consent semantics before implementation.

3. **Observation coverage — planned taxonomy vs actual instrumentation.** Ruby's roadmap accurately describes broad Source Health goals, but the current code diff only demonstrates a subset of observation points. Keep “enum/model exists”, “instrumentation exists”, and “behavior is tested” as three distinct completion states.

4. **Contract taxonomy mismatch — verified documentation inconsistency.** The Source Health Contract's operation table in section 3 omits `page_list_cache_read` and `page_list_cache_write`, while the implementation's `SourceOperation` enum and reader/cache code include both. The contract should list both operations so its normative taxonomy matches the implementation.

5. **Retention and clear-data UX — implementation gap to verify.** The repository layer currently prunes events after 30 days and caps storage at 10,000 events, and exposes `clearAll()`. The inspected changes do not establish a user-facing settings/control path for clearing diagnostics. The privacy requirement should not be marked complete until that path exists and is tested.

6. **Network context semantics — keep the current caution.** Android's active network capabilities can report a VPN transport and configured DoH preference, but this is device-level context. It does not prove that a specific extension request used the VPN tunnel or a particular DNS resolver. The contract's warning is correct and should remain.

7. **Build identity branches are not yet integrated.** The custom package identity and build workflow are on a separate branch from the Source Health implementation. A combined integration baseline must reconcile them before producing installable APKs.

## G.7 Open questions and evidence required

- Which exact VPN behavior does Nyx want automated: endpoint discovery only, automatic connection after prior opt-in, or per-session confirmation?
- Which VPN Gate endpoint metadata is trustworthy enough to use, and how will stale/unsafe endpoints be excluded?
- Which extension operations can be observed reliably without changing extension behavior or missing custom HTTP clients?
- Are there tests covering event persistence, retention, mapper round-trips, cancellation, and best-effort failure handling on the active branch?
- Where will the user inspect and clear Source Health records?
- What is the approved migration/backup path from an installed Mihon package to the new Yomira package?
- Will the private binary repository be created and used as the sole artifact destination before the first externally downloadable APK is produced?

These are not blockers to continuing safe Observation Foundation work. They are blockers only for the respective features or claims that depend on their answers.

---

**End of Geb's independent context contribution.**


# Ruby's Review of Geb's Contribution

**Reviewer:** Ruby  
**Review status:** Initial repository-backed cross-check  
**Reviewed against:** `main`, `feature/source-health-p0-1-event-foundation`, and `feature/yomira-continuous-development`  
**Review principle:** Preserve Geb's independent record. This section records corrections and reconciliations; it does not rewrite Geb's contribution.

## R.1 Findings confirmed by repository evidence

1. **The two feature branches are separate integration lines — VERIFIED.** At review time, `feature/source-health-p0-1-event-foundation` is 26 commits ahead of `main` and 0 behind; `feature/yomira-continuous-development` is 3 commits ahead and 0 behind. They are sibling branches based on the same main baseline, and neither contains the other's branch changes. The 26-commit count includes the shared-context/product-document work added after Geb's initial inspection. No merge is implied.
2. **Application identity conflict — VERIFIED.** The Source Health branch still declares `applicationId = "app.mihon"`. The development branch declares `applicationId = "app.yomira"` and adds the debug suffix `.dev`. A combined build cannot be assumed to have the intended Yomira identity until these changes are reconciled.
3. **The development workflow is manual and uploads an Actions artifact — VERIFIED.** The workflow is triggered by `workflow_dispatch`, optionally runs checks, builds the ARM64 debug APK, and uses `actions/upload-artifact`. It does not currently publish the APK to a separate private binary repository. Artifact access follows the source repository's GitHub access controls; do not describe this workflow as private binary publishing.
4. **Observation persistence and retention — VERIFIED by source inspection.** The repository implementation exposes recent-event retrieval and `clearAll()`, and prunes records older than 30 days or beyond 10,000 retained events. This does not establish a user-facing diagnostic-data clearing control.
5. **Best-effort observation behavior — VERIFIED by source inspection.** The observation service suppresses ordinary context/persistence exceptions so diagnostics do not propagate into the reader flow, while explicitly rethrowing coroutine cancellation. This is source-level evidence, not a runtime test result.
6. **Network context is device-level — VERIFIED by source inspection.** The Android provider reads the active network capabilities and configured DoH preference. Its own documentation correctly says this does not prove the route or resolver used by an individual extension request.

## R.2 Correction to Geb's discrepancy list

Geb's G.6 item 4 says the Source Health Contract operation table omits `page_list_cache_read` and `page_list_cache_write`. **That claim is not correct for the current branch version reviewed.**

The current `docs/architecture/source-health-contract.md`, section 3, already lists both operations. The implementation's `SourceOperation` enum also contains both. Therefore:
- Do not change the contract on the basis of this reported mismatch.
- Mark this particular finding as `superseded/incorrect` for the current branch state.
- If Geb observed an earlier revision, retain that only as historical context, not as an open discrepancy.

## R.3 Coverage: what is and is not established

- **OBSERVED:** The current branch diff adds reader/page-loader/cache instrumentation and the event storage/service foundation.
- **NOT ESTABLISHED:** The branch diff does not demonstrate runtime observation at extension loading, repository retrieval/trust, manga search, manga details, or chapter-list boundaries.
- **IMPORTANT DISTINCTION:** An operation identifier in `SourceOperation` is only a taxonomy/model entry. It is not proof that a call site emits events, and call-site presence is not proof that behavior is tested.
- **NOT ESTABLISHED:** The inspected repository files do not demonstrate a user-facing screen or settings action for viewing and clearing diagnostic records. The repository method `clearAll()` alone is not a completed user-facing privacy control.

These are bounded findings from the reviewed branch diff and files, not a claim that no such code could exist elsewhere without a targeted search.

## R.4 Product-context reconciliation

1. **Personal-use product vs public source:** These statements are compatible. “Personal-use” describes the intended product usage; it does not mean the source repository must be private. The source repository can be public while installable binaries remain separately controlled. Keep source visibility, intended audience, and binary distribution as three distinct properties.
2. **VPN integration:** Geb's record of prior discussion is useful and should remain attributed to Geb until Nyx confirms the intended behavior in a durable product decision. Source Health must remain observational. Any Yomira-scoped OpenVPN/VPN Gate capability is a separate feature with its own explicit opt-in, connection-control, endpoint-trust, and failure-handling contract. Do not infer authorization for automatic connection or rotation from the phrase “automatic selection.”
3. **Build and migration safety:** The application ID change from `app.mihon` to `app.yomira` creates a distinct Android package identity. A normal in-place update cannot transfer Mihon's app-private data across that identity change. A backup/restore or explicit migration plan must be validated before asking the user to switch installations.
4. **Branch integration is a real prerequisite for an installable combined build:** Preserve both branches' changes, reconcile package identity and schema migration state, and only then validate a combined build when Nyx wants one. This review did not trigger a build or GitHub Actions run.

## R.5 Review disposition

- **Confirmed and retained:** branch separation, package identity conflict, manual build workflow, local retention/clear repository API, best-effort observation semantics, and device-level network-context limitation.
- **Corrected:** the alleged missing `page_list_cache_read` / `page_list_cache_write` contract entries; both are already present.
- **Needs product-owner confirmation:** exact VPN automation/consent behavior and the final source-versus-binary distribution arrangement.
- **Needs further implementation audit:** full observation coverage, user-facing diagnostic-data controls, correlation continuity, response-body/cache-write boundaries, tests, and the eventual branch integration.
- **No build or GitHub Actions run was performed as part of this review.**

---

**End of Ruby's initial cross-review of Geb's contribution.**
