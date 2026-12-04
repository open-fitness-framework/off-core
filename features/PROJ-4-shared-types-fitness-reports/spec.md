# PROJ-4: Shared Types and Fitness Reports

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3 (strict JSON reader, `Validation`/`Violation`, typed values, timestamps, URI and local ID checks): every field check of this feature uses those building blocks.
- Followed by PROJ-5 (JCS bytes from the JSON tree, digests), PROJ-6 (signing and verification of the credential), PROJ-15 (profiles, definitions, trust policies, requests, decisions, which reuse the shared types defined here).

## User Stories
- As a developer of the OFE (producer) I want to build a fitness report credential in code and get every violation before I sign it, so that I never publish a report that other implementations reject.
- As a developer of the OVA (evaluator) I want to read a report payload into an immutable model with every structural rule of §4.3–§4.5 and §6 enforced, so that evaluation only works on well-formed reports.
- As a third-party implementer I want each violation to name a precise code and JSON Pointer, so that I can fix my producer without reading off-core's code.
- As the `off-conformance` suite I want reading and converting back to give the same JSON, and the same input to give the same violations, so that results can be compared across implementations.

## Out of Scope
- Profiles, assertion definitions, trust policies, evaluation requests and fitness decisions: PROJ-15.
- JCS byte output and computing or verifying SHA-256 digests over content: PROJ-5. This feature checks only the *form* of a `digest` object.
- JWS signing, verification, decoding the compact serialisation: PROJ-6.
- Checks that need another object or the evaluation instant (asset binding against the request, record against its `AssertionDefinition` – type, unit, range, `parameterSchema`, `requiredDetails` –, issuer and keys against the trust policy, freshness) and the time order `startedAt ≤ endedAt ≤ issuedAt ≤ evaluatedAt` (§6.2 "for admission"): PROJ-7 and PROJ-9.
- Validating the structure of extension fields (`credentialStatus`, selection scopes, sampled coverage): off-core supports no extension.
- Keeping the original JSON tree or bytes in the model.
- Producer conveniences beyond builders (e.g. copying a requirement's `statement` into a record): PROJ-11.
- RDF / JSON-LD projection (§6.3.1).

## Acceptance Criteria

### General
- [ ] AC-1: Given a report credential payload as a JSON tree or as bytes (read with the PROJ-3 reader), when it is read, then the result is a `Validation` holding either an immutable report model or **all** violations found; reading never throws for invalid input.
- [ ] AC-2: Given a report body (`offReport`) on its own, when it is read or built, then the same rules apply as inside the credential, and pointers are relative to the body.
- [ ] AC-3: Given any object of this feature built in code with its builder, when `build()` is called, then exactly the checks of reading run and the result is a `Validation` with the same codes and pointers as reading the equivalent JSON; an invalid model object cannot be created.
- [ ] AC-4: Given a valid model, when it is converted back to a JSON tree, then the tree equals the tree it was read from (member order aside): numbers and typed-value strings keep their original text, optional members that were absent stay absent, and no defaults are filled in.
- [ ] AC-5: Given several violations, then they are ordered by document position, then by code (as in PROJ-3), and the same input always yields the same list.
- [ ] AC-6: Given the codes of this feature, then each is documented with its mapping to a specification reason code: `VALIDITY_ORDER` → `INVALID_TIME`; `UNSUPPORTED_EXTENSION` → `UNSUPPORTED_EXTENSION`; every other new code (`MISSING_MEMBER`, `UNKNOWN_MEMBER`, `WRONG_JSON_TYPE`, `INVALID_ENUM_VALUE`, `EMPTY_ARRAY`, `DUPLICATE_LOCAL_ID`, `UNRESOLVED_EVIDENCE_REF`, `RECORD_FORM_MISMATCH`, `TOOL_REQUIRED`, `INVALID_CONTEXT`, `INVALID_CREDENTIAL_TYPE`, `SUBJECT_ID_MISMATCH`, `INVALID_DIGEST`, `FRAGMENT_NOT_ALLOWED`, `INVALID_MEDIA_TYPE`, `INVALID_VALUE`, `DUPLICATE_EXTENSION`, `UNDECLARED_EXTENSION`) → `INVALID_VALUE` (provisional); PROJ-3 codes as defined there.

### Members and JSON types
- [ ] AC-7: Given any object of this feature, when a required member is missing, then `MISSING_MEMBER` is reported with the pointer of the object and the member name in the message.
- [ ] AC-8: Given any object of this feature except `parameters` and `details`, when it contains a member the specification does not define for it, then `UNKNOWN_MEMBER` is reported at that member's pointer; this includes the credential payload (e.g. `name`, `description`).
- [ ] AC-9: Given a member with the wrong JSON type (including `null` for a required or optional member), then `WRONG_JSON_TYPE` is reported; an absent optional member and a member set to `null` are different.
- [ ] AC-10: Given an enumerated member (`digestKind`, `scope.kind`, `coverage.kind`, `assessment.mode`, record `kind`, `result.outcome`, `executionStatus`, evidence `role`), when its value is not exactly one of the specified strings (case-sensitive), then `INVALID_ENUM_VALUE` is reported.
- [ ] AC-11: Given `parameters` or `details`, then any JSON value is accepted except numbers that violate the PROJ-3 integer rule (PROJ-3 AC-14, AC-15).

### Shared types (§4.3–§4.5)
- [ ] AC-12: Given an `ArtifactRef`, then it has exactly `id` (absolute URI) and `digest`; a `digest` has exactly `algorithm`, which must be `sha-256`, and `value`, which must be 64 lowercase hexadecimal characters; otherwise `INVALID_DIGEST` (uppercase hex, 63 or 65 characters, other algorithms).
- [ ] AC-13: Given an asset binding, then `assetId`, `representationId` and `snapshotId` are absolute URIs, `digestKind` is `content` or `manifest`, and `digest` is a digest object as in AC-12.
- [ ] AC-14: Given `scope` `{"kind": "whole"}` and `coverage` `{"kind": "complete"}`, then they are accepted; any other member in them is `UNKNOWN_MEMBER`.

### Credential payload (§6.1)
- [ ] AC-15: Given `@context`, then it must be an array of exactly two entries: `"https://www.w3.org/ns/credentials/v2"` followed by the inline object of §6.1, compared as JSON (member order of the inline object insignificant, strings exact); otherwise `INVALID_CONTEXT`.
- [ ] AC-16: Given `type`, then it must be exactly `["VerifiableCredential", "OffFitnessReportCredential"]` in this order; otherwise `INVALID_CREDENTIAL_TYPE`.
- [ ] AC-17: Given the report `id`, then it must be an HTTPS URI (PROJ-3 AC-19) without a fragment; a fragment yields `FRAGMENT_NOT_ALLOWED`. The same applies to the body's `corrects`.
- [ ] AC-18: Given `issuer`, then it must be an HTTPS URI (fragment allowed).
- [ ] AC-19: Given `validFrom` and optional `validUntil`, then both are PROJ-3 timestamps, and `validUntil`, when present, must be later than `validFrom`; equal or earlier yields `VALIDITY_ORDER`.
- [ ] AC-20: Given `credentialSubject`, then it has exactly `id`, `type` and `offReport`; `type` must be `OffAssetSnapshot` (`INVALID_ENUM_VALUE`), and `id` must equal `offReport.subject.snapshotId` exactly (`SUBJECT_ID_MISMATCH` at `/credentialSubject/id`).

### Report body and assessment (§6.2)
- [ ] AC-21: Given the report body, then it has `specVersion` (exactly `0.3-draft`, PROJ-3 AC-21), `subject`, `scope`, `coverage`, `issuedAt` (timestamp), `assessment`, `assertions` and `evidence`, and optionally `requiredExtensions` and `corrects`.
- [ ] AC-22: Given `assertions`, when it is an empty array, then `EMPTY_ARRAY` is reported; `evidence` may be empty.
- [ ] AC-23: Given the assessment, then `id`, `operator` are absolute URIs, `mode` is one of `earl:automatic`, `earl:manual`, `earl:semiAuto`, `earl:undisclosed`, `earl:unknownMode`, `method` is an `ArtifactRef`, `endedAt` a timestamp, `tools` an array, and optionally `startedAt` (timestamp) and `configuration` (`ArtifactRef`).
- [ ] AC-24: Given `mode` `earl:automatic` or `earl:semiAuto`, when `tools` is empty, then `TOOL_REQUIRED` is reported at `/…/assessment/tools`; for the other modes an empty `tools` is accepted.
- [ ] AC-25: Given a tool entry, then it has exactly `id` (absolute URI) and `version` (non-empty string, otherwise `INVALID_VALUE`).
- [ ] AC-26: Given timestamps in the wrong order (`startedAt` after `endedAt`, `endedAt` after `issuedAt`), when the report body is read, then `VALIDITY_ORDER` (`INVALID_TIME`) at the later-checked field (`/assessment/startedAt` or `/assessment/endedAt`); `issuedAt` against `evaluatedAt` is checked during evaluation (revised 2026-12-04, off-specification#33).

### Records (§6.3)
- [ ] AC-27: Given a record, then `id` is a local identifier, `kind` is `test` or `measurement`, `definition` an `ArtifactRef`, `parameters` a JSON object (may be empty), `evidence` an array of local identifiers, `limitations` an array of strings (may be empty), and optionally `assertedBy` (absolute URI) and `details` (JSON object).
- [ ] AC-28: Given a `test` record, then it must have `result` and must not have `executionStatus` or `value`; `result` has `outcome` (`earl:passed`, `earl:failed`, `earl:cantTell`, `earl:inapplicable`, `earl:untested`) and optionally `reason`. A violation of this form yields `RECORD_FORM_MISMATCH` at the offending member (or at the record for a missing one).
- [ ] AC-29: Given `result.reason`, then it is allowed only with `earl:cantTell` and must be `EXECUTION_ERROR` or `INCONCLUSIVE`; otherwise `INVALID_VALUE`.
- [ ] AC-30: Given a `measurement` record, then it must have `executionStatus` and must not have `result`; `value` (a PROJ-3 typed value) is present exactly when `executionStatus` is `completed`; otherwise `RECORD_FORM_MISMATCH`.
- [ ] AC-31: Given two records or two evidence items with the same `id` in one report, then `DUPLICATE_LOCAL_ID` is reported at the second occurrence; record IDs and evidence IDs are separate namespaces.
- [ ] AC-32: Given a record's `evidence` entry that names no evidence item of the report, then `UNRESOLVED_EVIDENCE_REF` is reported at that entry; the same ID listed twice in one record is `DUPLICATE_LOCAL_ID`.

### Evidence items (§6.4)
- [ ] AC-33: Given an evidence item, then `id` is a local identifier, `resource` an `ArtifactRef`, `href` an HTTPS URI, `mediaType` a media type of the form `type/subtype` with optional parameters (RFC 6838 / RFC 9110 syntax, no registry check; otherwise `INVALID_MEDIA_TYPE`), `role` one of `log`, `result`, `reference`, `method`, `other`, and optionally `description` (any string).

### Extensions (§2.2)
- [ ] AC-34: Given `requiredExtensions` absent or `[]`, then it is accepted. _(Superseded by PROJ-16 AC-1: `[]` is `EMPTY_ARRAY`.)_
- [ ] AC-35: Given `requiredExtensions` with entries, then each entry is reported as `UNSUPPORTED_EXTENSION` at its pointer; entries must also be absolute URIs (`INVALID_URI`) and unique (`DUPLICATE_EXTENSION`).
- [ ] AC-36: Given extension fields together with a declaration in `requiredExtensions` (`credentialStatus`, `scope.kind` `selection`, `coverage.kind` `sampled`), then only the `UNSUPPORTED_EXTENSION` violations are reported; the extension fields themselves are not validated.
- [ ] AC-37: Given extension fields without a declaration, then `UNDECLARED_EXTENSION` is reported at the field (`/credentialStatus`, `/…/scope/kind`, `/…/coverage/kind`).

### Conformance with the specification and quality
- [ ] AC-38: Given the report credential of Appendix A.2, when it is read, then it is valid, and converting it back gives the identical JSON tree.
- [ ] AC-39: Given the model types, then they are immutable and thread-safe, and the package(s) use no network, file system, clock or global mutable state.
- [ ] AC-40: Given each rule of §4.3–§4.5, §6.1–§6.4 and §2.2 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: The top-level JSON value is not an object (array, string, number) → `WRONG_JSON_TYPE` at `""`.
- EC-2: A report with many problems (unknown member in a record, missing `issuer`, wrong digest) → all are reported in one result, in document order.
- EC-3: `credentialSubject.id` differs from `snapshotId` only by a trailing slash or case → `SUBJECT_ID_MISMATCH` (exact comparison, no normalization).
- EC-4: `validUntil` equal to `validFrom` → `VALIDITY_ORDER`.
- EC-5: `@context` with the two entries swapped, or with a third entry → `INVALID_CONTEXT`.
- EC-6: `type` as the single string `"OffFitnessReportCredential"` or with entries swapped → `INVALID_CREDENTIAL_TYPE`.
- EC-7: A completed measurement whose `value` is an invalid typed value (e.g. decimal `"1e3"`) → the PROJ-3 code at `/…/value/value`, no additional `RECORD_FORM_MISMATCH`.
- EC-8: A test record with `"result": {"outcome": "earl:failed", "reason": "EXECUTION_ERROR"}` → `INVALID_VALUE` (a crash is `earl:cantTell`, §6.3).
- EC-9: A measurement with `executionStatus` `error` and a `value` → `RECORD_FORM_MISMATCH` at `/…/value`.
- EC-10: `"validUntil": null` → `WRONG_JSON_TYPE`; omitting `validUntil` is valid.
- EC-11: Evidence item that no record references → valid.
- EC-12: Evidence ID equal to a record ID → valid (separate namespaces).
- EC-13: `corrects` equal to the report's own `id` → accepted here; meaning belongs to evaluation (§10.2).
- EC-14: `mode` `earl:manual` with `tools: []` → valid.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`: records, builders returning `Validation<T>`, names exactly as in the specification, Javadoc with spec sections.
- Uses the PROJ-3 building blocks for JSON, URIs, local IDs, typed values, timestamps and `specVersion`; does not reimplement them.
- Specification ambiguities raised on `open-fitness-framework/off-specification`; link them in the code where the interim behaviour is implemented:
  - [off-specification#10](https://github.com/open-fitness-framework/off-specification/issues/10): unknown members are rejected (AC-8)
  - [off-specification#11](https://github.com/open-fitness-framework/off-specification/issues/11): which fields are URIs, allowed `result.reason` values, `mediaType` syntax, and the reason code for a structurally invalid report (AC-6, AC-25, AC-29, AC-33)
- If one of these issues is resolved differently before this feature is built, the factory asks in its issue instead of following this spec.

## Open Questions
- [ ] _none_

## Product Decisions
- PROJ-4 is split: shared types and fitness reports here, profiles/definitions/policies/requests/decisions in PROJ-15. Keeps each factory run reviewable; PROJ-6 needs the report model first (2026-11-28).
- Unknown members are rejected in every OFF-defined object and in the credential payload; only `parameters` and `details` are free. Strict and explicit; typos become visible; same input, same decision across implementations (2026-11-28).
- PROJ-4 checks the structure within one report. The time order of §6.2 and all checks against other objects or `evaluatedAt` belong to evaluation, because the spec frames them as admission rules (2026-11-28).
- off-core supports no extension: every declared extension is `UNSUPPORTED_EXTENSION`, undeclared extension fields are `UNDECLARED_EXTENSION`; extension fields are not validated further (2026-11-28).
- Full round trip in one feature: read, build in code (same checks), convert back to a JSON tree. JCS bytes come from PROJ-5; the model does not keep the original JSON (2026-11-28).
- Fields the spec leaves open: identifiers are absolute URIs, report `id`/`corrects` HTTPS without fragment, `issuer`/`href` HTTPS, `result.reason` only `EXECUTION_ERROR`/`INCONCLUSIVE` with `earl:cantTell`, `mediaType` syntax-checked only (2026-11-28).
- Fine-grained off-core codes with a documented mapping; structural errors map to `INVALID_VALUE` provisionally until the spec names a code (2026-11-28).
- Superseded in part by PROJ-16 (2026-11-28): the specification issues are decided; unknown members (off-specification#10), field formats, `result.reason`, `mediaType` and the `INVALID_VALUE` mapping (#11) are decided rules, and `requiredExtensions: []` is rejected with `EMPTY_ARRAY` (AC-34 superseded by PROJ-16 AC-1).
- Revision 2026-12-04 (off-specification#33): `startedAt ≤ endedAt ≤ issuedAt` is a rule of the report body, so the reader reports `VALIDITY_ORDER` (AC-26); only `issuedAt ≤ evaluatedAt` stays an admission check (PROJ-9). Found by the off-conformance validator cases, done as a direct pull request.
