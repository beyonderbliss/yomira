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
