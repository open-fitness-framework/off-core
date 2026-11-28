# PROJ-7: Assertion Definition Checks and Plug-in Interface

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3 (typed values, exact comparison, `Validation`/`Violation`).
- PROJ-4 (report model: records, assessment, evidence items).
- PROJ-5 (verified artifact bytes, resolvers): must be merged before this feature is built.
- PROJ-15 (`AssertionDefinition`, `FitnessProfile` models; `parameterSchema` already checked against the metaschema).
- Followed by PROJ-9/PROJ-10 (evaluation uses these checks to exclude records, to declare a profile invalid and to report `UNSUPPORTED_DEFINITION`), PROJ-13 (adapter `info` lists supported definitions).

## User Stories
- As a developer of the OVA I want to declare exactly which assertion definitions my evaluator understands, so that every other definition yields `UNKNOWN` with `UNSUPPORTED_DEFINITION` instead of a guessed result.
- As a developer of the OVA I want records that contradict their definition (wrong kind, type, unit, range, parameters, missing details) to be excluded with the specification's reason codes, so that only consistent evidence is compared with a requirement.
- As a profile author I want a profile whose requirements contradict a supported definition to be rejected as invalid, with a pointer to the requirement, so that I can fix it.
- As a domain expert I want to add domain checks for a definition through a small plug-in interface, without being able to change how outcomes are decided, so that evaluation stays explainable.

## Out of Scope
- Matching records to requirements, comparing values with conditions, outcomes and aggregation: PROJ-10.
- Issuer authorization for a definition (`UNAUTHORIZED_DEFINITION`): PROJ-8.
- Turning results into evaluation errors and traces: PROJ-9/PROJ-10.
- Domain plug-ins for real definitions (guides, companion definitions); only a test plug-in for the §7.3 example is included. What PROJ-12 needs is decided there.
- Discovering definitions or plug-ins automatically (`ServiceLoader`, classpath scanning, network).
- Loading remote JSON Schema `$ref`s.
- A check of `expected` against `range` (not invalid per the specification).

## Acceptance Criteria

### Supported definitions
- [ ] AC-1: Given a list of entries, each with an `ArtifactRef`, the verified bytes of an `AssertionDefinition` document and either a plug-in or an explicit "generic only" flag, when the set of supported definitions is built, then the result is a `Validation` holding an immutable set or all violations.
- [ ] AC-2: Given an entry whose definition `id` differs from the `ArtifactRef`'s `id`, then `DEFINITION_ID_MISMATCH` is reported; whose bytes do not match the `ArtifactRef` digest, then `DIGEST_MISMATCH`; whose bytes are not a valid `AssertionDefinition` (PROJ-15), then those violations.
- [ ] AC-3: Given the same `ArtifactRef` in two entries, then `DUPLICATE_ENTRY`; given a plug-in whose declared `ArtifactRef` differs from its entry's, then `PLUGIN_MISMATCH`; given an entry with neither a plug-in nor the "generic only" flag, or with both, then `INVALID_VALUE`.
- [ ] AC-4: Given an entry whose `parameterSchema` contains a `$ref` that is not resolvable within the schema itself (remote or external), then `UNRESOLVABLE_SCHEMA_REFERENCE` is reported; no remote resource is loaded at any time.
- [ ] AC-5: Given a built set, when it is asked whether an `ArtifactRef` is supported, then the answer is yes only for an exact match of `id` and digest; the same `id` with another digest, or another version, is unsupported.
- [ ] AC-6: Given a built set, then it lists its supported `ArtifactRef`s in a deterministic order (for the adapter's `info`), each marked as "plug-in" or "generic only".
- [ ] AC-7: Given the entries' bytes are obtained through a PROJ-5 resolver, then a convenience builder resolves each `ArtifactRef` with verified resolution and reports `NOT_FOUND`, `DIGEST_MISMATCH` or `RESOURCE_LIMIT` per entry as violations.

### Record checks (§6.3, §7.1)
- [ ] AC-8: Given a record whose definition is not supported, when it is checked, then the result is "unsupported" and no further check runs.
- [ ] AC-9: Given a record whose `kind` differs from the definition's `kind`, then `KIND_MISMATCH` is reported (→ `INVALID_VALUE`).
- [ ] AC-10: Given a record whose `parameters` do not satisfy `parameterSchema` (JSON Schema 2020-12), then `SCHEMA_VIOLATION` is reported with the pointer of the offending parameter and the schema keyword location in the message (→ `INVALID_VALUE`); this applies to every record kind and status.
- [ ] AC-11: Given a completed measurement whose `value.type` differs from `valueType`, then `VALUE_TYPE_MISMATCH` (→ `INVALID_VALUE`); whose `value.unit` differs from `unit` (exact string), then `UNIT_MISMATCH` (→ `UNIT_MISMATCH`).
- [ ] AC-12: Given a completed measurement with a `range`, when its value is below `minimum` or above `maximum` (inclusive bounds, exact arithmetic), then `OUT_OF_RANGE` (→ `INVALID_VALUE`); values equal to a bound are accepted.
- [ ] AC-13: Given a completed measurement whose `details` lack a member named in `requiredDetails`, then `MISSING_REQUIRED_DETAIL` with the member name (→ `INVALID_VALUE`); `requiredDetails` is not checked for tests or measurements without a value.
- [ ] AC-14: Given a record with several generic problems, then all of them are reported, ordered by pointer, then code; the plug-in is not called.
- [ ] AC-15: Given a record that passes the generic checks and an entry with a plug-in, then the plug-in's record check runs and its problems are added; an entry marked "generic only" runs no further check.
- [ ] AC-16: Given a record that passes all checks, then the result is "consistent" with no problems.

### Requirement checks (§5.2, §7.1)
- [ ] AC-17: Given a profile, when its requirements are checked against the supported set, then the result is a `Validation` of the profile: requirements with an unsupported definition are reported as "unsupported" (not a violation), all others are checked.
- [ ] AC-18: Given a requirement whose `statement.parameters` do not satisfy `parameterSchema`, then `SCHEMA_VIOLATION` at `/requirements/<i>/statement/parameters/…`.
- [ ] AC-19: Given a requirement whose definition `kind` is `test` and whose `expected.type` is not `boolean`, or whose definition `kind` is `measurement` and whose `expected.type` differs from `valueType`, then `VALUE_TYPE_MISMATCH` at `/requirements/<i>/condition/expected`; given `decimal`/`integer` with a different `expected.unit`, then `UNIT_MISMATCH`.
- [ ] AC-20: Given a requirement whose `expected` lies outside the definition's `range`, then no violation is reported.
- [ ] AC-21: Given requirement-check violations, then all of them over all requirements are returned, each documented as making the profile invalid (spec reason code `INVALID_PROFILE`), with the fine-grained code kept.
- [ ] AC-22: Given a requirement that passes the generic checks and an entry with a plug-in that offers a requirement check, then that check runs and its problems are added with the same consequence.

### Plug-in interface
- [ ] AC-23: Given the `DefinitionPlugin` interface, then a plug-in declares one `ArtifactRef`, provides a record check (record, definition, read-only report context: subject, assessment, evidence items) and optionally a requirement check (requirement, definition); both return lists of problems with a pointer and a code.
- [ ] AC-24: Given a plug-in record problem, then its code must be one of `INVALID_VALUE`, `UNIT_MISMATCH`, `INCONCLUSIVE`, and its pointer must lie within the record; a plug-in requirement problem must use `INVALID_VALUE` or `UNIT_MISMATCH` with a pointer within the requirement.
- [ ] AC-25: Given a plug-in that throws, or returns a problem with another code or a pointer outside its object, then off-core catches it: a record is excluded with `PLUGIN_FAILURE` (→ `EXECUTION_ERROR`), a requirement makes the profile invalid with `PLUGIN_FAILURE`; the message names the plug-in's `ArtifactRef` and the exception class, and no exception leaves off-core.
- [ ] AC-26: Given a plug-in, then it cannot set or change an outcome, a condition result or a decision; the interface only allows reporting problems.
- [ ] AC-27: Given the test plug-in for the §7.3 example definition (height completeness), then a record whose decimal `value` equals `presentRecords / eligibleRecords` truncated downward to 12 decimal places is consistent, a different value yields `INVALID_VALUE` at `/value`, counts that are not integer strings yield `INVALID_VALUE` at `/details/…`, and `eligibleRecords` `"0"` with a completed measurement yields `INCONCLUSIVE`.

### Determinism and quality
- [ ] AC-28: Given the same supported set, record or profile, then the result is identical on every call, on Java 21 and 25, with any locale and time zone; each `parameterSchema` is compiled once when the set is built.
- [ ] AC-29: Given the codes of this feature, then each is documented with its mapping: `KIND_MISMATCH`, `SCHEMA_VIOLATION`, `VALUE_TYPE_MISMATCH`, `OUT_OF_RANGE`, `MISSING_REQUIRED_DETAIL` → `INVALID_VALUE` (records) / `INVALID_PROFILE` (requirements); `UNIT_MISMATCH` → `UNIT_MISMATCH` / `INVALID_PROFILE`; `PLUGIN_FAILURE` → `EXECUTION_ERROR` / `INVALID_PROFILE`; `DEFINITION_ID_MISMATCH`, `PLUGIN_MISMATCH`, `UNRESOLVABLE_SCHEMA_REFERENCE` → configuration errors of the supported set (no spec reason code).
- [ ] AC-30: Given the package(s) of this feature, then they use no network, no file system, no clock and no global mutable state; the supported set is immutable and thread-safe.
- [ ] AC-31: Given each rule of §5.2 and §7.1 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: Empty list of entries → valid, empty set; every definition is unsupported.
- EC-2: Range with only `minimum` → only the lower bound is checked.
- EC-3: Measurement with `executionStatus` `error` and a definition with `requiredDetails` → no detail check, no value check; parameters are still checked.
- EC-4: Test record for a measurement definition → `KIND_MISMATCH`; the plug-in is not called.
- EC-5: Decimal value `"0.980"` with range maximum `"0.98"` → accepted (exact comparison).
- EC-6: `parameterSchema` with a local `$ref` (`#/$defs/x`) → valid; `$ref` to `https://…` → `UNRESOLVABLE_SCHEMA_REFERENCE` at build time.
- EC-7: Requirement with `expected` `{"type": "integer", …}` for a `decimal` definition → `VALUE_TYPE_MISMATCH` (no integer-to-decimal coercion).
- EC-8: Plug-in returns an empty list for a record with odd values → consistent; plug-ins decide domain checks.
- EC-9: Plug-in returns `INCONCLUSIVE` → record excluded with `INCONCLUSIVE`; outcome logic stays in PROJ-10.
- EC-10: Plug-in throws `StackOverflowError` → treated as `PLUGIN_FAILURE`; an `OutOfMemoryError` is not caught.

## Technical Requirements (optional)
- JSON Schema 2020-12 with the library from `docs/stack.md` (networknt); remote `$ref` loading off.
- Follows `docs/stack.md` and `docs/design-system.md` (plug-ins are passed in explicitly, SPI names end in their role).

## Open Questions
- [ ] _none_

## Product Decisions
- Support is declared explicitly by exact `ArtifactRef`, with the definition document as verified bytes; no discovery, no inferred compatibility (2026-11-28).
- An entry has a plug-in or is explicitly "generic only", because some definitions (§7.3) require domain checks; generic support must be a conscious choice (2026-11-28).
- Generic record checks: kind and parameter schema for all records; type, unit, range and required details for completed measurements only; all problems collected; plug-in only after the generic checks pass (2026-11-28).
- Requirement checks against a supported definition make the profile invalid (`INVALID_PROFILE`); `expected` outside `range` is not invalid (2026-11-28).
- Plug-ins can only report problems (exclude a record, invalidate a profile), never set outcomes; failures are caught and become `PLUGIN_FAILURE` (2026-11-28).
- Remote `$ref`s in `parameterSchema` make the definition unusable at build time, so checks stay deterministic and offline (2026-11-28).
- Only a test plug-in for the §7.3 example is included; real domain plug-ins are not part of off-core (2026-11-28).
