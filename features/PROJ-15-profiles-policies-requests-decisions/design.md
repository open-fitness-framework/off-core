# Design: PROJ-15 Profiles, Assertion Definitions, Trust Policies, Requests, Decisions

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core.model                         (exported; PROJ-4 types stay unchanged)
|   +-- Fitness profile (§5)
|   |   +-- FitnessProfile          id, version, name, purpose, requirements, requiredExtensions, classification
|   |   +-- Purpose                 id + description
|   |   +-- Requirement             id, description, statement, condition, evidence
|   |   +-- Statement               definition (ArtifactRef) + parameters
|   |   +-- Condition               operator + expected (PROJ-3 TypedValue)
|   |   +-- EvidenceConstraints     allowedIssuers, allowedMethods, maxAssessmentAgeSeconds, allowedCoverage, evidenceAccess
|   |   +-- EvidenceAccess          summary (retrievable belongs to E2)
|   +-- Assertion definition (§7.1)
|   |   +-- AssertionDefinition     all members of §7.1; kind reuses RecordKind (test | measurement)
|   |   +-- ValueRange              optional minimum / maximum
|   +-- Trust policy (§8.2)
|   |   +-- TrustPolicy             id, version, trustedIssuers, policy-level constraints, requiredExtensions
|   |   +-- TrustedIssuer           issuer, keys, allowedDefinitions
|   |   +-- TrustedKey / KeyAlgorithm   id, algorithm (ES256), key
|   |   +-- PublicKeyJwk            x + y of a public P-256 JWK (kty EC and crv P-256 are fixed)
|   +-- Evaluation request (§9)
|   |   +-- EvaluationRequest
|   +-- Fitness decision (§11)
|       +-- FitnessDecision, Evaluator, DecisionError
|       +-- EvaluationStatus, DecisionResult (FIT | NOT_FIT | NOT_ASSESSABLE; null = no result)
|       +-- RequirementResult, RequirementOutcome
|       +-- AcceptedTraceEntry / PredicateResult, ExcludedTraceEntry
+-- ...core.model.internal                (not exported)
    +-- ReportReader                PROJ-4 checks; its helpers become package-private for reuse
    +-- ProfileReader               §5 checks (+ evidence constraints, shared with the policy)
    +-- DefinitionReader            §7.1 checks
    +-- SchemaCheck                 parameterSchema against the bundled 2020-12 metaschema (networknt)
    +-- PolicyReader                §8.2 checks, JWK and P-256 curve check
    +-- DecisionReader              §9 and §11 checks
    +-- ArtifactWriter              model (or builder fields) → JSON tree for all new types
```
Same entry points as PROJ-4: every type has `read(JsonValue)` and `toJson()`; the five top-level types also read bytes; larger types have `builder()`, small ones `of(...)`; all return `Validation`.

## B) Data model
Nothing is stored; immutable values only:
- Strings are kept exactly; timestamps are `Instant`; durations `Long`; typed values are PROJ-3 `TypedValue`; `parameters`, `classification` and `parameterSchema` keep the original JSON object.
- Optional members are nullable: absent stays absent, no defaults are filled in (`allowedCoverage`, `evidenceAccess`). `allowedCoverage: []` stays `[]`.
- Fixed content is not stored: `specVersion`, `type`, JWK `kty` and `crv`.
- Extension content never appears in a valid model (a declaration is always `UNSUPPORTED_EXTENSION`), so `acceptance`, `advisory`, `verificationResources`, E4 policy fields, `statusChecks`, `sampled` and `retrievable` have no Java representation.
- The decision's `result` is nullable and is always written (as `null` when there is none).

## C) Technical decisions
- **PROJ-4 machinery reused.** The new readers are static check functions that take the PROJ-4 `ReportReader` (its violation list, build/check mode and helpers). Builders write JSON and read it; record constructors check and throw `IllegalArgumentException`. Violations are sorted by `DocumentOrder`.
- **`type`.** Missing → `MISSING_MEMBER`; not a string → `WRONG_JSON_TYPE`; any other string → `INVALID_ENUM_VALUE` at `/type`.
- **Set-like arrays** (`allowedIssuers`, `allowedMethods`, `allowedCoverage`, `allowedDefinitions`, `requiredExtensions`, requirement-result `reasons`): the second occurrence of an equal JSON value (object member order ignored) gets `DUPLICATE_ENTRY`. `reportResources` and excluded-trace `reasons` are not set-like.
- **`requiredExtensions`.** Entries: `UNSUPPORTED_EXTENSION` at each, `INVALID_URI`, `WRONG_JSON_TYPE`, duplicates `DUPLICATE_ENTRY` (AC-6 names `requiredExtensions` explicitly; reports keep PROJ-4's `DUPLICATE_EXTENSION`). `[]` is `EMPTY_ARRAY` in a profile only (§5.1); policy and request accept `[]` like reports (PROJ-4 convention).
- **Extension fields.** Profile: `acceptance`/`advisory` (E3), `allowedCoverage` entry `sampled` (E1), `evidenceAccess` `retrievable` (E2). Policy: `sampled` (E1), `retrievable` (E2), `allowNoCredentialStatus`/`maxStatusAgeSeconds` (E4). Request: `scope.kind` `selection` (E1), `verificationResources` (E5). Declared → not looked at; undeclared → `UNDECLARED_EXTENSION` at the field (the array entry for `sampled`). Decision: `advisory` and `statusChecks` → `UNSUPPORTED_EXTENSION` at the member.
- **Condition.** `operator` enum, `expected` PROJ-3 typed value; if both are valid and the type does not allow the operator, `OPERATOR_NOT_ALLOWED` at `…/condition/operator`.
- **Definition form.** Missing required member for the form (`valueType` for a measurement, `unit` for a numeric type) → `DEFINITION_FORM_MISMATCH` at the definition; a member that should not be there → at that member, not validated further. `range` with a non-numeric value type → at `/range`. A bound of another type or unit → at the bound. `minimum` > `maximum` (exact PROJ-3 comparison) → `INVALID_RANGE` at `/range`. If `kind` or `valueType` is invalid, the dependent form checks are skipped.
- **`parameterSchema`.** Not an object → `WRONG_JSON_TYPE` (JSON type first, as everywhere). An object is converted to a Jackson tree and validated as an *instance* of the 2020-12 metaschema that ships inside networknt. Its own `$ref`s are data and never resolved; the schema loader is built with remote fetching off, so even the metaschema comes from the classpath. One `INVALID_SCHEMA` at `/parameterSchema`, whose message names the first failing keyword, instance location and metaschema location (stable text, no localized library message). A number Java cannot represent (e.g. `1e9999999999`) is `INVALID_SCHEMA`; nesting deeper than the default reader depth limit is `RESOURCE_LIMIT`.
- **Metaschema is a constant.** The compiled metaschema is created once (class holder, eagerly initialised validators) and only read afterwards; it holds no data of any input. No other static state.
- **JWK.** `d` present → always `INVALID_KEY` at `…/key/d` ("a private key must never be part of a trust policy"). `kty` ≠ `EC` → `INVALID_KEY` at `/kty`, nothing else of the key is checked. Otherwise members (`MISSING_MEMBER`, other extras `UNKNOWN_MEMBER`); `crv` ≠ `P-256` → `INVALID_KEY` at `/crv` and no coordinate checks; `x`/`y` must be canonical base64url without padding of exactly 32 bytes → else `INVALID_KEY` at that member; if both are fine and the point is not on P-256 (coordinate ≥ p or y² ≠ x³ − 3x + b mod p) → `INVALID_KEY` at `…/key`. Pure `BigInteger` arithmetic with the curve constants, no crypto provider.
- **Uniqueness in the policy.** `issuer` duplicates → `DUPLICATE_ENTRY` at `…/issuer`; key `id`s across all entries → `DUPLICATE_ENTRY` at `…/keys/<j>/id`.
- **Decision form.** `completed` with `result: null` → `DECISION_FORM_MISMATCH` at `/result`; `completed` with errors → at `/errors`; `error` with a non-null result → at `/result`; `error` without errors → at `/errors`. Skipped if `evaluationStatus` or `result` is invalid.
- **Reason codes** (`reasons`, excluded-trace `reasons`, `errors[].code`): a core code of the closed list of §11 or `X_…`, else `INVALID_REASON_CODE` (E2/E4 codes: `UNSUPPORTED_EXTENSION`); each array and the errors need a listed code; requirement reasons fit the outcome (revised 2026-12-04, see spec).
- **URIs.** Issuers HTTPS with fragment allowed; key `id` HTTPS with fragment; trace `report` HTTPS without fragment (`FRAGMENT_NOT_ALLOWED`); every other identifier an absolute URI.
- **Codes.** New: `DUPLICATE_ENTRY`, `INVALID_RANGE`, `DEFINITION_FORM_MISMATCH`, `INVALID_SCHEMA`, `INVALID_KEY`, `DECISION_FORM_MISMATCH`, `INVALID_REASON_CODE`, all → `INVALID_VALUE` (provisional, off-specification#11). `OPERATOR_NOT_ALLOWED` exists (PROJ-3, already `INVALID_VALUE`).

## D) Dependencies
- `com.networknt:json-schema-validator` 3.0.9 (already chosen in `docs/stack.md` and managed in the parent POM) → added to `off-core`; brings Jackson 3 (`tools.jackson`) and slf4j-api. `module-info` requires `com.networknt.schema` and `tools.jackson.databind` (not exported to users).

## E) Backend needed?
No. Library feature without storage, service or network.

## Deviation: Appendix A.3 key (off-specification#17)
The public key in Appendix A.3 is not on P-256 (y² ≠ x³ − 3x + b mod p), like all example keys in the specification and the guides ([off-specification#17](https://github.com/open-fitness-framework/off-specification/issues/17)). As decided in the issue (option 1): the curve check stays; the A.3 fixture for AC-40 is the specification's example with only `x`/`y` replaced by a freshly generated P-256 public key (no private key is stored anywhere). A separate test shows that the unchanged A.3 gives `INVALID_KEY` at `/trustedIssuers/0/keys/0/key`.

## Decision Log
- **Static check functions over `ReportReader`** | **Alternative:** a new reader hierarchy | **Trade-off:** reuses the PROJ-4 helpers and codes unchanged; the helpers lose `private` but stay in the non-exported package (2026-11-28)
- **Metaschema validation of the schema as data** | **Alternative:** compile the schema with networknt | **Trade-off:** compiling would try to resolve `$ref`s; validating against the metaschema checks exactly what AC-19 asks without touching any referenced resource (2026-11-28)
- **`DUPLICATE_ENTRY` for `requiredExtensions` of the new objects** | **Alternative:** PROJ-4's `DUPLICATE_EXTENSION` | **Trade-off:** follows AC-6, which lists `requiredExtensions`; both map to `INVALID_VALUE` (2026-11-28)
- **`[]` accepted for `requiredExtensions` in policy and request** | **Alternative:** `EMPTY_ARRAY` as in profiles | **Trade-off:** the spec only makes profiles stricter (AC-14, EC-15); policy and request keep the PROJ-4 convention (2026-11-28)
- **`parameterSchema` non-object is `WRONG_JSON_TYPE`** | **Alternative:** `INVALID_SCHEMA` | **Trade-off:** JSON type before content, as for every other member (AC-4) (2026-11-28)
- **`kind` of a definition reuses `RecordKind`** | **Alternative:** a separate enum | **Trade-off:** the same two values; PROJ-7 compares record and definition kind directly (2026-11-28)

## Implementation
- Built as planned: 19 records and 6 enums in `model`; `ProfileReader`, `DefinitionReader`, `PolicyReader`, `DecisionReader`, `SchemaCheck`, `ArtifactWriter` in `model.internal`. 7 new codes in `ViolationCode`.
- networknt is added with `jackson-dataformat-yaml` excluded (off-core reads only JSON). slf4j-api comes along; without a provider it prints one warning and logs nothing.
- The decision builder writes an unset `result` as JSON `null` (the member is required and nullable), so a builder can never produce `MISSING_MEMBER` for it.
- Fixtures: `src/test/resources/spec/a1-profile.json`, `a3-trust-policy.json` (unchanged, off the curve), `a3-trust-policy-on-curve-key.json` (only `x`/`y` replaced), `a4-request.json`, `a5-decision.json`, copied from the specification.
