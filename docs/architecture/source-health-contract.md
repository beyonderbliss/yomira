# Yomira Source Health Contract

**Version:** 1.0  
**Status:** Architecture baseline  
**Scope:** Source Observation, Network Context, Health Assessment, and Source Caretaker  
**Implementation status:** Observation foundation and deterministic Source Health Evaluator v1 are partially implemented. This document remains the normative target; unimplemented integration points are not implied to be complete.

## 1. Purpose

The Source Health system observes source operations, classifies their outcomes, and assesses source availability in context. It provides evidence to Source Caretaker without taking ownership of Mihon's existing extension, source, reader, cache, or migration pipelines.

The system must distinguish at least:

- Extension loading and compatibility failures.
- Repository retrieval and trust failures.
- Source search, manga details, and chapter-list failures.
- Page-list retrieval failures.
- Image URL resolution failures.
- Image download failures.
- Network, access-policy, challenge, and rate-limit conditions.
- Local cache, storage, and image-processing failures.

A failure in one operation must not automatically mark every other operation as failed.

## 2. Normative principles

The terms **MUST**, **MUST NOT**, **SHOULD**, and **MAY** are used as normative requirements.

### 2.1 Observation, assessment, and action are separate

1. **Observation** records what happened during an operation.
2. **Assessment** interprets one or more observations within a defined context.
3. **Action** offers or performs a recovery step subject to its own safety and consent rules.

Assessment MUST NOT rewrite observations. AI MUST NOT invent evidence, override deterministic observations, or independently authorize migration.

### 2.2 Health is contextual and per operation

Health MUST be assessed for a source-operation pair and a network context, not only as one global boolean.

For example, a source may be healthy for `manga_search` and `chapter_list`, but fail at `image_url`. A source may also work on a user-selected VPN connection while being inaccessible on another network.

### 2.3 A single failure is not proof that a source is broken

A timeout, HTTP 403, DNS error, empty result, or image decode error MUST NOT by itself trigger a `SOURCE_FAILURE` conclusion or migration.

### 2.4 Local-first and privacy-preserving

Health observation and assessment MUST work locally without an account, cloud service, AI provider, API key, or network telemetry upload. The reader MUST remain usable if all optional AI or cloud features are unavailable.

## 3. Operation taxonomy

Every observation MUST identify one operation from this taxonomy:

| Operation ID | Meaning | Layer |
|---|---|---|
| `extension_load` | Load and initialize an installed extension | Extension |
| `repository_fetch` | Retrieve or parse an extension repository index | Repository |
| `manga_search` | Search for manga | Source |
| `manga_details` | Retrieve manga details | Source |
| `chapter_list` | Retrieve a manga's chapter list | Source |
| `page_list` | Retrieve pages for a chapter | Reader/source |
| `page_list_cache_read` | Read or deserialize a cached page list | Local |
| `page_list_cache_write` | Persist a page list in the local cache | Local |
| `image_url` | Resolve a page to its image URL when required | Reader/source |
| `image_download` | Retrieve image bytes | Reader/source |
| `image_cache_read` | Read a cached image | Local |
| `image_cache_write` | Persist downloaded image data | Local |
| `image_decode` | Decode/process image data for display | Local |

Local operations MUST NOT lower a website's source-health assessment. Extension and repository health MUST remain distinct from source website health.

## 4. Observation Event Contract

Each observed operation SHOULD emit one immutable event. An event describes one attempt, not the final health of a source.

### 4.1 Logical event fields

| Field | Requirement | Description |
|---|---|---|
| `event_id` | Required | Unique event identifier |
| `correlation_id` | Required | Groups attempts belonging to one logical operation |
| `source_id` | Conditional | Stable source identity; absent for operations that do not target a source |
| `extension_id` | Conditional | Installed extension/package identity, where applicable |
| `operation` | Required | Operation taxonomy identifier |
| `occurred_at` | Required | Timestamp with timezone/UTC representation |
| `duration_ms` | Optional | Elapsed operation duration when measurable |
| `outcome` | Required | `success`, `failure`, `cancelled`, `skipped`, or `unknown` |
| `failure_class` | Conditional | Normalized failure class; absent for success |
| `http_status` | Optional | HTTP status when available |
| `exception_type` | Optional | Sanitized exception class, never its unrestricted message |
| `network_context` | Optional | Network facts observed for this attempt |
| `cache_context` | Optional | Whether the result came from or interacted with cache |
| `attempt_number` | Required | One-based attempt number within the correlation |
| `origin` | Required | `network`, `cache`, `local`, or `unknown` |

The JSON below is illustrative, not a required serialization format:

```json
{
  "event_id": "uuid",
  "correlation_id": "uuid",
  "source_id": "stable-source-id",
  "extension_id": "extension.package.name",
  "operation": "image_download",
  "occurred_at": "2026-12-24T12:00:00Z",
  "duration_ms": 1250,
  "outcome": "failure",
  "failure_class": "http_access_denied",
  "http_status": 403,
  "exception_type": null,
  "network_context": {
    "transport": "wifi",
    "vpn_active": true,
    "network_validated": true
  },
  "cache_context": {
    "used": false,
    "cache_hit": false
  },
  "attempt_number": 1,
  "origin": "network"
}
```

### 4.2 Event semantics

- Each retry MUST create a new event with the same `correlation_id` and a new `event_id`.
- Cancellation MUST be recorded as `cancelled`, not source failure.
- A cache hit MUST use `origin: cache`; it MUST NOT count as a live network success.
- A missing optional field MUST remain unknown/absent. The system MUST NOT infer a value.
- Event records MUST be append-only from the perspective of the assessment pipeline. Corrections, if ever needed, should be represented as new records.

### 4.3 Prohibited event data

Events MUST NOT store:

- Cookies, authorization headers, access tokens, or credentials.
- Request or response bodies, page HTML, or manga/image content.
- Full private URLs or query parameters that may contain tokens or session identifiers.
- Unnecessary user identifiers or detailed browsing history.

The system SHOULD retain only the minimum sanitized metadata needed for diagnosis.

## 5. Failure classification

An event may contain one normalized primary failure class:

| Failure class | Meaning |
|---|---|
| `dns_failure` | Hostname resolution failed |
| `connection_failure` | A connection could not be established |
| `timeout` | The operation timed out |
| `connection_interrupted` | An established connection was interrupted |
| `http_access_denied` | Server returned an access-denied response |
| `http_rate_limited` | Server indicated rate limiting |
| `challenge_protected` | A recognizable challenge-protection response was observed |
| `resource_not_found` | Requested resource was not found |
| `empty_result` | Operation completed but returned no usable result |
| `parse_failure` | Response structure could not be parsed |
| `invalid_image_response` | Downloaded response was not a valid expected image |
| `image_decode_failure` | Local image decoding failed |
| `cache_failure` | Local cache read/write failed |
| `extension_failure` | Extension could not load or execute correctly |
| `repository_failure` | Repository index could not be retrieved or processed |
| `unknown_failure` | Available evidence does not support a more specific class |

### 5.1 Classification rules

- HTTP 403 means access was denied; it does not prove geo-blocking, ISP filtering, or source death.
- HTTP 404 means the requested resource was not found; it does not prove the entire source is unavailable.
- HTTP 429 means rate limiting; it does not mean the source is dead.
- DNS resolution errors indicate a name-resolution failure; they do not prove deliberate DNS filtering.
- An empty search result is not a network failure.
- A challenge class requires recognizable evidence of a challenge response.
- Invalid image bytes and decode failures must be distinguished from transport failures.
- The original sanitized exception category and HTTP status SHOULD be retained alongside the normalized class.

The classifier MUST distinguish observed facts from inferred possible causes.

## 6. Network Context Contract

Network context describes conditions observed around an attempt. It does not prove the exact route taken by an individual request.

Supported logical fields:

- `transport`: Wi-Fi, cellular, Ethernet, VPN, other, or unknown.
- `vpn_active`: true, false, or unknown.
- `network_validated`: true, false, or unknown.
- `doh_configured`: true, false, or unknown, if observable.
- `doh_provider_id`: optional configured provider identifier, if relevant and available.
- `observed_at`: timestamp for the network snapshot.

The implementation MUST NOT claim that a request traversed a VPN solely because Android reported an active VPN transport. VPN status is contextual evidence, not proof of per-request routing.

### 6.1 Comparative network observations

Comparisons are valid only when the operation and target are sufficiently comparable. The system SHOULD compare the same source and operation, ideally the same resource, across user-selected network conditions.

Example:

| Test context | Result |
|---|---|
| VPN off | HTTP 403 |
| VPN on | Success |
| Alternate DNS | Not tested |

Assessment: `NETWORK_RESTRICTED`, with an explanation that access differs by observed network context. The exact cause remains unknown. Migration MUST NOT be recommended solely on this evidence.

Network changes and tests MUST remain user-controlled. Yomira MUST NOT automatically enable VPN, change DNS, or attempt to evade website access controls.

## 7. Health Assessment Contract

An assessment is scoped to:

`(source_id, operation, network_context_profile)`

It MUST include:

- `status`
- `confidence`
- `assessed_at`
- `last_observed_at`
- `evidence_event_ids`
- `reason_codes`
- `is_stale`

### 7.1 Status values

| Status | Meaning |
|---|---|
| `HEALTHY` | The operation succeeded in the observed context |
| `DEGRADED` | The operation succeeds but has evidence of instability or material performance regression |
| `NETWORK_RESTRICTED` | Evidence indicates availability differs by network context |
| `CHALLENGE_PROTECTED` | A recognizable challenge is preventing or interrupting access |
| `SOURCE_FAILURE` | Repeated, operation-specific evidence supports a source or extension implementation failure |
| `UNKNOWN` | Evidence is insufficient, contradictory, or stale |

A successful operation proves success only for that operation and context at that time. It does not guarantee future availability or health of other operations.

### 7.2 Confidence

Confidence expresses evidence strength, not source quality or probability of success.

- `LOW`: one ambiguous observation or insufficient context.
- `MEDIUM`: repeated or corroborating observations, but plausible alternative causes remain.
- `HIGH`: reproducible, operation-specific evidence with relevant network and local causes reasonably excluded.

The implementation MUST NOT use a universal failure count as the sole threshold for `SOURCE_FAILURE`. Thresholds, if introduced, must be operation-aware, context-aware, documented, and testable.

### 7.3 Freshness

Assessments MUST expose their last observation time. Stale assessments MUST be marked stale and treated as `UNKNOWN` for decisions that require current availability.

Cache hits MUST NOT refresh network health. A local read can refresh local cache availability only.

## 8. Reader and cache observation contract

The reader integration MUST distinguish these stages:

1. `page_list`
2. `image_url`
3. `image_download`
4. `image_cache_read` / `image_cache_write`
5. `image_decode`

A chapter that remains readable from cache does not prove that its source is currently reachable. A page-list cache entry or stored image URL may also be stale or expired.

The observation boundary SHOULD include the full response-body consumption and cache-write outcome where technically possible. Receiving HTTP headers alone MUST NOT be treated as proof that the complete image download succeeded.

Local chapters and offline loader paths MUST be identified as local operations and MUST NOT alter remote source health.

Retry attempts MUST remain individually visible. A later success may resolve the logical operation, but MUST NOT erase earlier failure evidence.

## 9. Source Migration Gate

Source Caretaker may offer migration only when all applicable gates pass:

1. The failure affects an operation relevant to the user's current task.
2. The evidence is not merely a cache, local storage, or image-decoding failure.
3. Network context and any VPN/non-VPN difference have been considered.
4. An alternative source has been found.
5. Manga identity has been validated beyond title-only matching.
6. Chapter lists have been compared.
7. Chapter numbering, specials, volumes, language, and scanlator differences have been considered where available.
8. The user receives a clear explanation and explicitly approves migration.

### 9.1 Decision guidance

| Evidence | Permitted response |
|---|---|
| Works with user-enabled VPN | Explain network-dependent access; do not auto-migrate |
| HTTP 429 | Recommend waiting or reducing request frequency |
| One timeout | Retry or gather more observations |
| Image decode failure | Investigate image data and local processing |
| Repeated page-list failure | Continue diagnosis; search alternatives only when appropriate |
| Source demonstrably unavailable | Search for alternatives |
| Alternative identity not validated | Do not migrate |
| Alternative validated | Offer migration for user approval |

Migration MUST preserve the original source and reading progress until validation and user approval are complete. Uncertain chapter mappings MUST be surfaced rather than silently guessed.

## 10. Storage, retention, and privacy

- Observation events and assessments MUST be stored locally by default.
- No cloud account, API key, or telemetry upload may be required.
- Users MUST be able to clear diagnostic data.
- Retention SHOULD be configurable and documented; implementation must not silently retain detailed events indefinitely.
- No manga content, page images, cookies, tokens, or full private request URLs may be sent to AI.
- Optional AI may assist with semantic title matching or user-facing explanations using minimal metadata. It MUST NOT be the sole authority for health classification or migration.

## 11. Integration boundaries

The Source Health system is an additive Yomira layer. It MUST preserve Mihon's existing lifecycle, cancellation, threading, and exception semantics.

Planned observation/integration points:

| Existing area | Responsibility |
|---|---|
| Extension manager | Read extension load and installed-state outcomes |
| Source manager | Resolve stable source identity |
| Source API boundary | Observe source operations |
| HTTP page loader | Observe page list, image URL resolution, and image download |
| Chapter cache | Observe cache read/write and complete response consumption |
| Reader page holders | Observe local image-processing outcomes |
| Existing migration use cases | Supply inputs to migration validation |

Prefer narrow observers, wrappers, or decorators at stable boundaries. Do not replace the extension manager, source manager, reader pipeline, or migration engine merely to add health observation. Do not rely exclusively on the primary HTTP client interceptor because extensions may use custom clients.

### 11.1 Verified observation coverage audit — 2026-12-25

Audit scope: current implementation on `integration/yomira-branch-reconciliation`. “Observed” means a call to the existing local `SourceObservation` contract was found in the runtime path; it does not imply runtime/device validation.

| Operation / area | Current implementation evidence | Coverage |
|---|---|---|
| `chapter_list` | `UpdateMangaFromRemote` wraps `update.chapters()`; records success, non-local empty result, and thrown failure. It supplies source ID and the loaded extension package when available. | **Partial** — `source.getMangaUpdate(...)` and `update.manga()` are outside the wrapper. An eager exception from `getMangaUpdate` is not recorded as a chapter-list event. |
| `page_list` | `HttpPageLoader.getPages()` records cache-served results as `CACHE` and live `getPageList()` success/failure as `NETWORK`. | **Observed** |
| `image_url` | `HttpPageLoader.internalLoadPage()` records `getImageUrl()` success/failure and page attempt number. | **Observed** |
| `image_download` | `HttpPageLoader` records transport failures and records success only after the response body has been consumed and `ChapterCache.putImage()` completes. A response-body read failure is kept separate from local cache-write failure. | **Observed** |
| Page-list cache read/write | `ChapterCache.getPageList()` and `putPageList()` record cache outcomes, including misses/skips and failures. | **Observed** |
| Image cache read/write | `ChapterCache.getImageFile()` and `putImage()` record cache outcomes. | **Observed** |
| `image_decode` | Pager and webtoon page holders report local decode/processing failures through `ReaderViewModel.observeImageDecodeFailure()`. | **Partial** — failure-only; no success event is emitted. |
| Cached image stream read | Pager and webtoon holders report a local stream-read failure as `IMAGE_CACHE_READ` / `CACHE_FAILURE`. | **Observed** |
| `manga_search` | Global search observes `Source.getSearchManga()` in `SearchViewModel`; source browse observes each `SourceSearchPagingSource` page request. Empty result pages are recorded as successful completed searches; generated `NoResultsException` is not recorded as a failure. Popular/latest listings remain outside this operation. | **Observed** |
| `manga_details` | `UpdateMangaFromRemote` wraps `update.manga()` with success/failure observation, source ID, extension package when loaded, duration, and normalized failure metadata. | **Observed** |
| `extension_load` | `ExtensionManager.loadExtensions()` updates existing loaded/not-loaded state flows, but does not emit `EXTENSION_LOAD` events. | **Missing** |
| `repository_fetch` | Extension-store fetches flow through `ExtensionStoreRepositoryImpl` / `ExtensionStoreService`; no `REPOSITORY_FETCH` event is emitted. | **Missing** |

#### 11.2 Source search and manga details instrumentation — 2026-12-25

Implemented at the existing Mihon operation boundaries:

- Global search and migration search share `SearchViewModel`; both record one `MANGA_SEARCH` event per source attempt. Migration search therefore uses the same observation path without a separate observer. Search text and filters are not persisted.
- Source browse records one `MANGA_SEARCH` event per requested page. Popular/latest listings are intentionally not mislabeled as search. In the data module, `HttpSource` is classified as `NETWORK`; other source implementations remain `UNKNOWN` because the data module does not depend on Mihon's `source-local` implementation. This avoids a reverse module dependency solely to label local sources.
- A completed empty search response is a successful operation. The paging layer may still return its existing `NoResultsException` to preserve UI behavior; that sentinel is not classified as a source failure.
- Cancellation is rethrown and is not recorded as a failure. Existing paging error results and global-search error UI remain unchanged.
- `UpdateMangaFromRemote` records `MANGA_DETAILS` around `update.manga()`. This operation is observed even when `updateDetails` is false because Mihon still calls the method to obtain remote memo/details data.
- The `source.getMangaUpdate(...)` factory call remains outside both wrappers. Its contract may eagerly perform more than one operation, so attributing an eager exception specifically to details or chapter-list would be misleading. `CHAPTER_LIST` continues to observe only `update.chapters()`.

The new observers make no extra network requests. Source identity is retained; the extension package is attached where the existing `ExtensionManager` can resolve it. Failure classification uses the existing normalized taxonomy. No query text, filter values, request/response bodies, or private URLs are stored.

#### Coverage boundaries and interpretation

- The live source map in `SourceManager` and the loaded/not-loaded extension flows already provide current availability and compatibility state. They should be read directly; a stub returned by `getOrStub()` is not proof that a live source is loaded.
- `ExtensionManager.getExtensionPackage(sourceId)` can enrich observations with a package ID only while the extension is loaded. Reader page observations currently carry source ID but not extension package ID; this is optional metadata, not a reason to introduce a second registry.
- `SourceHealthEvaluator` currently requires a non-null source ID. Extension-load and repository-fetch evidence without a source ID must not be forced into source-health assessments; those are separate extension/repository health dimensions.
- Cache and image-processing events are deliberately local evidence. They must not be interpreted as proof of remote source availability.
- No extra probes or network requests are needed to fill these gaps. Instrument the existing operation boundaries and preserve their current exception, cancellation, paging, and UI behavior.

#### Audit conclusion

The reader pipeline has the strongest coverage: live page-list, image URL, image download, cache stages, and image-processing failures are already observed. `manga_search` and `manga_details` are now instrumented at their existing call boundaries. Remaining coverage gaps include extension loading and repository retrieval; these should be addressed at their existing manager/repository boundaries, not by expanding the reader pipeline or replacing Mihon state management.

## 12. Acceptance criteria

The implementation is not complete until tests demonstrate all of the following:

- Successful search and reading operations produce healthy assessments only for those operations and contexts.
- An image-download failure does not mark search or chapter-list operations unhealthy.
- HTTP 403 without VPN and success with VPN produces a network-restricted assessment, not source-broken.
- HTTP 429 is not classified as source failure.
- DNS failure is not automatically classified as source failure.
- A page list served from cache is not counted as live network success.
- A cached image read is not counted as live source success.
- Image decode failure is classified as local processing failure.
- Retry success does not erase prior failure events.
- A local chapter failure does not lower remote source health.
- Incognito reading activity is not used to infer taste or reading preference.
- An unvalidated alternative cannot pass the migration gate.
- Declining migration leaves the original source and reading progress intact.
- Stale assessments are not used as proof of current availability.

## 13. Implementation phases

### P0 — Observation foundation
- Define event model and operation taxonomy.
- Add source-operation observation boundaries.
- Capture network context without overclaiming route information.
- Observe reader/PageLoader and cache stages.
- Add local event storage and user-controlled clearing.

### P1 — Health assessment
- Implement deterministic failure classification.
- Add per-operation and per-network-context assessment.
- Add confidence, evidence references, and freshness.
- Add comparative network assessment.

**Implemented in Evaluator v1:**
- Reads the existing local observation repository (up to 1,000 recent events); no additional storage or network requests.
- Groups assessments by source, operation, and the exact observed network-context snapshot.
- Exposes status, confidence, assessment/last-observed timestamps, up to 20 evidence event IDs, reason codes, and staleness.
- Uses a 24-hour freshness window. Stale evidence produces `UNKNOWN`.
- Detects a network-context difference when an HTTP access-denied observation and a success for the same source-operation pair occur in distinct observed contexts within the 24-hour freshness window.
- Requires at least three repeated, same-class parse/extension/repository failures without a success before returning `SOURCE_FAILURE`. Repeated timeouts, DNS failures, connection failures, and rate limits do not independently produce that status.
- Confidence is deliberately conservative: ambiguous network failures cannot reach `HIGH`; repeated healthy results, corroborated network-context differences, or stronger deterministic failure evidence are required.

**Current v1 boundaries:**
- Assessments require a non-null source ID; events without one remain stored but are not grouped by this evaluator.
- Cache/local observations are kept out of remote-operation assessments. Cache and image-processing operations remain separate operation groups.
- The evaluator does not trigger retries, source changes, VPN/DNS changes, or migration.
- Existing observation coverage is still incomplete at some source boundaries; an absent assessment means insufficient captured evidence, not proof of health.

### P1 runtime consumer — Extension details

The first runtime consumer is the existing extension-details screen:

- `ExtensionDetailsViewModel` invokes the deterministic `SourceHealthEvaluator` against the existing local observation repository when a loaded extension's details are subscribed.
- Results are filtered to source IDs owned by that extension and passed to the existing source rows.
- Each row presents operation-specific status, confidence, and observed network context. Assessments from different operations or network contexts are not collapsed into one extension-wide health score.
- The row adds conservative, human-readable next-step guidance for stale evidence, rate limits, network errors/restrictions, challenge responses, repeated deterministic failures, and local cache/image-processing issues. Guidance never changes source settings or initiates recovery.
- An empty assessment list is presented as “No observations recorded yet”; it is not presented as proof that the source is healthy.
- Evaluation failures are logged and isolated from extension management. Enable/disable, source preferences, cookies, and uninstall behavior remain unchanged.
- The view is refreshed when the details state is newly subscribed (for example, after leaving and reopening the screen). No polling, active probes, new repository, or additional network request is introduced.

### P2 — Source Caretaker
- Add repository health and trust assessment.
- Add alternative source discovery.
- Add manga identity matching.
- Add migration validation.

### P3 — Recovery orchestration
- Provide guided diagnosis and recovery recommendations.
- Request explicit approval for migration.
- Validate post-migration chapter and reading-progress continuity.

## 14. Non-goals

Version 1 does not:

- Automatically enable or configure VPN or DNS.
- Bypass website access controls or challenge protections.
- Automatically distribute third-party extension APKs.
- Guarantee that a source is legally authorized or safe.
- Replace Mihon's extension or reader architecture.
- Require AI for deterministic diagnostics.
- Upload manga content, credentials, or reading history to cloud services.

## 15. Architectural invariants

1. An inaccessible source is not automatically a broken source.
2. A cached success is not a live network success.
3. A failed image is not automatically a failed reader or source.
4. Health is scoped to an operation and observed network context.
5. Observations are immutable evidence; assessments are revisable interpretations.
6. Alternative discovery does not authorize migration.
7. Migration requires validation and explicit user approval.
8. The core reader remains functional without AI or cloud services.


## 16. Home Personalization and Source Health boundary

Home Personalization and Source Health are related only through a narrow, future-facing availability boundary. They must not become one scoring system.

- Source Health assessments describe observed operational behavior scoped to a source, operation, and observed network context. They are diagnostic evidence, not user preference, quality endorsement, popularity, or proof that two source entries represent the same manga.
- `HEALTHY`, `DEGRADED`, `NETWORK_RESTRICTED`, `CHALLENGE_PROTECTED`, `SOURCE_FAILURE`, and `UNKNOWN` must never be converted into positive/negative taste signals or ranking weights.
- The current Home foundation and its local reading sections remain independent of Source Health availability. No Source Health evaluator call, extension request, retry, network probe, VPN action, or source migration is introduced by Home Personalization.
- A future discovery surface may consult a verified, fresh, operation-relevant assessment only as optional availability context or an eligibility constraint. Missing or stale evidence remains unknown; it must not be treated as healthy or unavailable.
- Source Health events must not be repurposed as reading-history, preference, or feedback events. They contain no manga content and do not establish that the user liked, disliked, completed, or abandoned an entry.
- Source-specific manga identity remains separate from operational source identity. A health assessment for one source entry must not transfer to another extension or be used as cross-source manga identity evidence.

### 16.1 Incognito boundary for Home feedback

Home feedback has a separate persistence boundary and must not change Mihon's existing Incognito behavior:

- Existing `GetIncognitoState`, Reader lifecycle, route behavior, banner, and keyboard semantics remain unchanged.
- Known Incognito preference writers (global More switch, per-extension toggle, relaunch reset, and app-preference restore) serialize through the app-scoped `IncognitoWriteCoordinator`.
- The feedback-only `HomeFeedbackIncognitoPolicy` resolves a source identity before acquiring the coordinator; unresolved/non-local sources fail closed. The policy is evaluated while holding the coordinator.
- Once feedback persistence is implemented, the same coordinator must remain held through the complete SQL transaction, including commit, rollback, and cancellation. The current foundation does not yet include a feedback repository or feedback table, so it does not claim that this transaction boundary is already exercised.
- Source Health observation and evaluation do not acquire the Home feedback coordinator and do not change Incognito preferences.

This separation allows Home Personalization to respect Incognito without coupling the Source Health evaluator to preference or recommendation logic.


### 16.2 Incognito and diagnostic observations — explicit limitation

The current Source Health observation implementation is not gated by `GetIncognitoState`. Reader/page-loader/cache call sites can therefore persist sanitized operational events while Incognito is active. The event model records source/operation/time/outcome and limited diagnostic context; it does not store manga titles, chapter URLs, page content, cookies, or credentials.

This does **not** change Mihon's existing Incognito guards for reading progress, history, or tracker updates, and Source Health events are not inputs to Home Personalization. However, it means Incognito is not currently a guarantee of zero local diagnostic traces. Whether Incognito should suppress Source Health observations as well is a separate product/privacy decision and must not be silently changed as part of the Home feedback coordinator work.
