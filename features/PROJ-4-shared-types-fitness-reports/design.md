# Design: PROJ-4 Shared Types and Fitness Reports

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core.model                       (§4.3–§4.5, §6.1–§6.4, §2.2; exported)
|   +-- Shared types (§4.3–§4.5)
|   |   +-- Digest                 algorithm (sha-256) + 64 lowercase hex value
|   |   +-- ArtifactRef            id + digest
|   |   +-- AssetBinding           assetId, representationId, snapshotId, digestKind, digest
|   |   +-- DigestKind             content | manifest
|   |   +-- Scope / ScopeKind      {"kind": "whole"}
|   |   +-- Coverage / CoverageKind {"kind": "complete"}
|   +-- Fitness reports (§6)
|   |   +-- FitnessReportCredential  the JWS payload (§6.1): id, issuer, validFrom, validUntil, report
|   |   +-- FitnessReport            the report body "offReport" (§6.2)
|   |   +-- Assessment / AssessmentMode / Tool
|   |   +-- AssertionRecord          one test or measurement record (§6.3)
|   |   +-- RecordKind, TestResult, Outcome, ResultReason, ExecutionStatus
|   |   +-- EvidenceItem / EvidenceRole (§6.4)
|   +-- Extensions                 the OFF extension URIs E1–E5 (§2.2)
+-- ...core.model.internal         (not exported)
    +-- ReportReader               every structural check, JSON tree → model
    +-- ReportWriter               model (or builder fields) → JSON tree
    +-- MediaTypes                 syntax check for mediaType
    +-- DocumentOrder              sorts violations by document position, then code
```
Every model type offers `read(JsonValue)` and `toJson()`. The credential and the report body also read bytes (through the PROJ-3 reader). Types with many fields have a `builder()`; small ones (`Digest`, `ArtifactRef`, `Tool`, `TestResult`) have `of(...)`; both return a `Validation`.

## B) Data model
Nothing is stored; the model is a set of immutable values:
- URIs and identifiers are kept as the exact strings (no normalization), timestamps as `Instant` (whole seconds), typed values as the PROJ-3 `TypedValue` (original text kept), `parameters`/`details` as the original JSON object (numbers keep their text).
- Optional members are nullable fields: absent stays absent. `requiredExtensions` remembers the difference between "absent" and `[]`, so the round trip gives the same tree.
- Fixed content is not stored: `@context`, `type`, `credentialSubject.type` are constants, and `credentialSubject.id` is always the report's `subject.snapshotId` (a valid model cannot have anything else).
- A valid model never contains extension content: any declared extension makes the report invalid (`UNSUPPORTED_EXTENSION`), so scope is always `whole` and coverage `complete`.

## C) Technical decisions
- **One set of checks for everything.** Reading JSON, builders and even the record constructors run the same checks: a builder writes its fields into a JSON tree (absent fields become absent members) and reads that tree. So a builder reports exactly the codes and pointers of reading the equivalent JSON (AC-3), and nothing can get out of sync.
- **Invalid objects cannot exist.** Java records always have a public constructor. Each constructor writes its components as JSON and runs the checks of that object; if anything is wrong it throws `IllegalArgumentException` (a programming error, like PROJ-3's `TypedValue`). Normal callers use `read`, `builder()` or `of(...)`, which return a `Validation` instead.
- **Collect, then sort.** Checks collect every violation in one pass. At the end the list is sorted by document position (pre-order: an object before its members, members in document order, array elements by index), then by code name; ties keep the order of discovery. The same input always gives the same list.
- **Member checks first, then values.** For every object: missing required members (`MISSING_MEMBER`, pointer of the object, member name in the message), members the spec does not define (`UNKNOWN_MEMBER`, at that member; `parameters` and `details` are free, issue off-specification#10), then the value of each member.
- **JSON type before content.** A member of the wrong JSON type (including `null`) gets `WRONG_JSON_TYPE` and no further check; this applies to URIs, timestamps, local IDs and `specVersion` too, instead of the PROJ-3 code for non-strings. Exceptions: `@context` and `type` are compared as whole JSON values against the fixed values, so any deviation, including a single string, is `INVALID_CONTEXT` / `INVALID_CREDENTIAL_TYPE` (EC-6).
- **Record form.** For a `test` record a missing `result` is `RECORD_FORM_MISMATCH` at the record, a present `executionStatus` or `value` at that member. For a `measurement`, a missing `executionStatus` or a missing `value` with `completed` is reported at the record, a present `result`, or a `value` with another status, at that member. A member that should not be there is not validated further; a `value` that belongs there is validated with the PROJ-3 typed value checks (EC-7). If `kind` is invalid, present members are validated but the form is not checked.
- **Local IDs.** Record IDs and evidence IDs are separate namespaces; the second occurrence of an ID gets `DUPLICATE_LOCAL_ID`. Evidence references are resolved against the evidence item IDs of the same report (`UNRESOLVED_EVIDENCE_REF`). A record read on its own cannot resolve references, so this check only runs inside a report body.
- **Extensions.** Each `requiredExtensions` entry gets `UNSUPPORTED_EXTENSION` (off-core supports none), plus `INVALID_URI`/`DUPLICATE_EXTENSION`/`WRONG_JSON_TYPE` where they apply. An extension field counts as declared when its URI is listed: `…/extensions/E1` for scope `selection` and coverage `sampled`, `…/extensions/E4` for `credentialStatus`. Declared fields are not looked at; undeclared ones get `UNDECLARED_EXTENSION` at the field (`/credentialStatus`, `/…/scope/kind`, `/…/coverage/kind`) and their other members are not checked.
- **URIs.** `id`/`corrects` must be HTTPS (PROJ-3 check) and must not contain `#` (`FRAGMENT_NOT_ALLOWED`); `issuer` and `href` are HTTPS with fragment allowed; every other identifier is an absolute URI. `credentialSubject.id` is compared to `subject.snapshotId` as exact strings.
- **mediaType.** RFC 6838 restricted names for type and subtype (letter or digit first, up to 127 characters), followed by RFC 9110 parameters (`;` with optional whitespace, `name=value`, value a token or quoted string). ASCII only. No registry lookup (off-specification#11).
- **Time.** Only `validUntil` > `validFrom` is checked here (`VALIDITY_ORDER`, at `/validUntil`). The order `startedAt ≤ endedAt ≤ issuedAt` is an admission rule and belongs to evaluation (AC-26).
- **Codes.** New codes are added to the one `ViolationCode` enum with their mapping: `VALIDITY_ORDER` → `INVALID_TIME`, `UNSUPPORTED_EXTENSION` → `UNSUPPORTED_EXTENSION`, all other new codes → `INVALID_VALUE` (provisional, off-specification#11).
- **Safety.** No recursion depth problem: OFF objects have a fixed shape (at most a few levels); free subtrees (`parameters`, `details`) are checked with the PROJ-3 iterative walk. No clock, network, files or static mutable state.

## D) Dependencies
None. Only the JDK, JSpecify and the PROJ-3 building blocks.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **Builders write JSON and read it** | **Alternative:** separate validation code for builders | **Trade-off:** a little extra work per build, but identical codes and pointers are guaranteed by construction (2026-11-28)
- **Constructors validate and throw** | **Alternative:** final classes with private constructors | **Trade-off:** keeps `record`s as the design system requires; each object is checked again when constructed (a few levels deep, linear in size) (2026-11-28)
- **`credentialSubject.id`, `@context`, `type` not stored** | **Alternative:** store them as fields | **Trade-off:** a valid model can only have one value for them, so storing them would only allow inconsistent objects (2026-11-28)
- **Shared types in `model`, not `canon`** | **Alternative:** put `ArtifactRef` into `canon` as listed in the stack | **Trade-off:** PROJ-4 needs `ArtifactRef` now; PROJ-5 adds digest computation in `canon` on top of this type (2026-11-28)
- **`UNSUPPORTED_EXTENSION` also for non-string entries** | **Alternative:** only `WRONG_JSON_TYPE` | **Trade-off:** AC-35 says "each entry"; the extra code costs nothing and keeps the report rejected for the right reason (2026-11-28)

## Implementation
- Built as planned in `org.openfitnessframework.off.core.model` (exported) and `model.internal` (not exported): 12 model records, 9 enums, `Extensions`; `ReportReader`, `ReportWriter`, `MediaTypes`, `DocumentOrder`. 20 new codes in `ViolationCode`.
- Entry points: `read(JsonValue)` on every type, `read(byte[])` / `read(byte[], JsonLimits)` on `FitnessReportCredential` and `FitnessReport`, `toJson()` on every type, `builder()` for the six larger types and `of(...)` for `Digest` (also `sha256`), `ArtifactRef`, `Tool`, `TestResult`; constants `Scope.WHOLE`, `Coverage.COMPLETE`.
- A builder's JSON has its members in specification order; violations are therefore in the order of that tree. Reading the same members in another order gives the same codes and pointers, possibly in another order (document order).
- Detail: if `evidence` is missing or not an array, record references are not resolved (only the missing or wrong `evidence` member is reported), to avoid follow-up errors.
- The Appendix A.2 payload is a test fixture (`src/test/resources/spec/a2-report-credential.json`), copied unchanged from the specification.
- The PROJ-3 mapping test now checks only the PROJ-3 codes; the PROJ-4 codes have their own test, and a test checks that both together are all codes.
