# QA Report: PROJ-4 Shared Types and Fitness Reports (#20)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · **Base commit:** `ef9f2c7` (+ QA fix in the same push), Java 21

## Result
**Production-ready:** Yes
- Acceptance criteria: 40 of 40 passed
- Edge cases: 14 of 14 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 open (1 finding fixed during QA, see below)
- `./mvnw -B verify` green: 549 tests in off-core, coverage 99.2 % lines / 95.5 % branches (gates 90 / 85)

## Acceptance criteria
- ✅ AC-1: credential and body read from a tree or bytes (strict reader, default or caller limits) into `Validation`; reader errors are passed through (`FitnessReportCredentialTest.bytes`, `FitnessReportTest.bodyBytes`); no exception for invalid input.
- ✅ AC-2: `FitnessReport.read` on its own, pointers relative to the body (`bodyAlone`); inside the credential prefixed with `/credentialSubject/offReport` (`bodyPointers`).
- ✅ AC-3: builders and `of(...)` write their fields as JSON and read it, so they produce the same codes and pointers (builder tests for credential, body, assessment, record, evidence, binding); record constructors throw `IllegalArgumentException` for invalid components.
- ✅ AC-4: `toJson()` gives the read tree for A.2, every variant with optional members (`validUntil` absent, `requiredExtensions: []`, `corrects`, `startedAt`, `configuration`, `description`, boolean value), number text in `parameters` kept.
- ✅ AC-5: document order then code (`manyProblems`, `sameLocationByCode`, `documentOrder` – numeric array index, escaped names); repeated, concurrent and locale/time-zone-changed reads equal (`ModelConstraintsTest`).
- ✅ AC-6: mapping of all 20 new codes (`ViolationCodeMappingTest`), documented in `ViolationCode` Javadoc.
- ✅ AC-7: `MISSING_MEMBER` at the object pointer with the member name in the message, for every object type.
- ✅ AC-8: `UNKNOWN_MEMBER` at the member, incl. `name`/`description` in the payload, `credentialSubject`, result, tool, scope/coverage; `parameters`/`details` free.
- ✅ AC-9: wrong JSON types incl. `null` (`validUntil`, `startedAt`, `reason`, `description`, `value`, …) → `WRONG_JSON_TYPE`; absent optional members valid.
- ✅ AC-10: all eight enumerated members, case-sensitive → `INVALID_ENUM_VALUE`.
- ✅ AC-11: any JSON in `parameters`/`details`; `1.5`, `5e0`, `-0`, 2^53 rejected with the PROJ-3 codes.
- ✅ AC-12: digest `sha-256` + 64 lowercase hex; uppercase, 63/65 characters, non-hex, other algorithms → `INVALID_DIGEST`; `ArtifactRef` exactly `id` (absolute URI) + `digest`.
- ✅ AC-13: asset binding URIs, `digestKind` `content`/`manifest`, digest.
- ✅ AC-14: `whole`/`complete` accepted, extra members `UNKNOWN_MEMBER`.
- ✅ AC-15: exact `@context`, inline object member order free; swapped, third entry, single, string, `null`, changed inline → `INVALID_CONTEXT`.
- ✅ AC-16: exact `type`; single string, swapped, missing/extra entries, case → `INVALID_CREDENTIAL_TYPE`.
- ✅ AC-17: report `id` and `corrects`: HTTPS, fragment → `FRAGMENT_NOT_ALLOWED`.
- ✅ AC-18: `issuer` HTTPS, fragment allowed.
- ✅ AC-19: timestamps; `validUntil` equal or earlier → `VALIDITY_ORDER` at `/validUntil`.
- ✅ AC-20: `credentialSubject` members, `type` `OffAssetSnapshot`, `SUBJECT_ID_MISMATCH` at `/credentialSubject/id`.
- ✅ AC-21: required/optional body members, `specVersion` exact.
- ✅ AC-22: empty `assertions` → `EMPTY_ARRAY`; empty `evidence` valid.
- ✅ AC-23: assessment members and formats.
- ✅ AC-24: `TOOL_REQUIRED` for automatic/semiAuto with `[]`; other modes accept `[]`.
- ✅ AC-25: tool exactly `id` + non-empty `version` (`INVALID_VALUE`).
- ✅ AC-26: `startedAt` > `endedAt` > `issuedAt` not reported.
- ✅ AC-27: record members and formats.
- ✅ AC-28: test form (`RECORD_FORM_MISMATCH` at record or member), all five outcomes.
- ✅ AC-29: `reason` only `EXECUTION_ERROR`/`INCONCLUSIVE` with `earl:cantTell`, else `INVALID_VALUE`.
- ✅ AC-30: measurement form for all five statuses.
- ✅ AC-31: duplicate record / evidence IDs at the second occurrence; separate namespaces.
- ✅ AC-32: `UNRESOLVED_EVIDENCE_REF`; ID twice in a record → `DUPLICATE_LOCAL_ID`.
- ✅ AC-33: evidence item members; 9 valid and 17 invalid media types, 127-character name limit.
- ✅ AC-34: absent or `[]` accepted.
- ✅ AC-35: `UNSUPPORTED_EXTENSION` per entry, plus `INVALID_URI`, `DUPLICATE_EXTENSION`, `WRONG_JSON_TYPE` where they apply.
- ✅ AC-36: declared `credentialStatus` (E4), `selection`/`sampled` (E1) not validated, only `UNSUPPORTED_EXTENSION`.
- ✅ AC-37: undeclared → `UNDECLARED_EXTENSION` at `/credentialStatus`, `/…/scope/kind`, `/…/coverage/kind`; declaring another extension is not enough.
- ✅ AC-38: Appendix A.2 (copied unchanged into the test resources) valid and round-trips identically.
- ✅ AC-39: records with final fields and defensive copies (unmodifiable lists, copies of caller lists), no static mutable state, source scan for network/file/clock/reflection APIs, concurrent reads (`ModelConstraintsTest`, `FitnessReportTest.immutable`).
- ✅ AC-40: every test has a display name with the spec section; coverage gates hold.

## Edge cases
- ✅ EC-1 top-level array/string/number/null/boolean → `WRONG_JSON_TYPE` at `""` · ✅ EC-2 many problems in one result in document order · ✅ EC-3 trailing slash / case → `SUBJECT_ID_MISMATCH` · ✅ EC-4 equal validity → `VALIDITY_ORDER` · ✅ EC-5 · ✅ EC-6 · ✅ EC-7 `"1e3"` → `INVALID_DECIMAL` at `/…/value/value` only · ✅ EC-8 · ✅ EC-9 · ✅ EC-10 · ✅ EC-11 · ✅ EC-12 · ✅ EC-13 · ✅ EC-14

## Findings fixed during QA
- **Medium (fixed):** a non-object `value` in a completed measurement (`null`, a string) was reported as `INVALID_TYPED_VALUE` (PROJ-3 code) instead of `WRONG_JSON_TYPE` (AC-9). Now the JSON type is checked first; test added.

## Security and robustness
- No network, files, clock or global state; no reflection. Reading never throws for invalid input (constructors throw only for programmer-supplied invalid components).
- Denial of service: input size is bounded by the PROJ-3 reader limits; all checks are linear. 20,000 records (valid, and with 20,000 violations) read in about one second (`LargeReportTest`). Free subtrees are walked iteratively (no stack overflow).
- Messages quote input values, but they are plain text for humans; nothing is executed or interpreted.

## Notes
- Builders write members in specification order. Reading the same members in another order gives the same codes and pointers, possibly in another order (document order of that tree).
- If `evidence` is missing or not an array, record references are not resolved, to avoid follow-up errors.
