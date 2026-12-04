# PROJ-15: Profiles, Assertion Definitions, Trust Policies, Requests, Decisions

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3 (strict JSON reader, `Validation`/`Violation`, typed values, comparison operators, timestamps, durations, URI and local ID checks).
- PROJ-4 (shared types: `ArtifactRef`, digest, asset binding, scope; the reading/building/round-trip conventions and codes): this feature reuses them and must not be built before PROJ-4 is merged.
- Followed by PROJ-7 (definition checks), PROJ-8 (trust policy matching), PROJ-9/PROJ-10 (evaluation, which builds the decision), PROJ-11 (producer helpers).

## User Stories
- As a developer of the OVA (evaluator) I want to read profiles, assertion definitions, trust policies and evaluation requests into immutable models with every structural rule of §5, §7.1, §8.2 and §9 enforced, so that evaluation only starts on well-formed inputs and reports `INVALID_PROFILE` / `INVALID_REQUEST` precisely.
- As a developer of the OVA I want to build a fitness decision in code that cannot violate §11, so that every decision off-core emits is well-formed.
- As a profile or policy author (OFC, third parties) I want every mistake reported with a code and a JSON Pointer, including a private key accidentally left in a trust policy, so that I can fix it before publishing.
- As the `off-conformance` suite I want to read decisions of any implementation and compare them, and to get identical results for identical input.

## Out of Scope
- Everything that needs a second object or the evaluation instant (PROJ-7 to PROJ-10):
  - request `purpose` against the profile's `purpose.id`;
  - request `requiredExtensions` against the union of profile and policy;
  - a requirement's expected type or unit, and its `parameters`, against the definition (`parameterSchema`, `valueType`, `unit`);
  - `decidedAt ≥ evaluatedAt`;
  - one requirement result per profile requirement;
  - whether a requirement result's `outcome` is consistent with its `reasons` and traces.
- Combining profile and policy constraints (intersection, smaller maximum age): PROJ-8.
- Matching issuers, keys and definitions against reports; verifying signatures: PROJ-6, PROJ-8.
- Validating `parameters` against `parameterSchema` (only the schema itself is checked here): PROJ-7.
- Structure of extension fields (E1–E5); off-core supports no extension.
- JCS bytes and digests over content: PROJ-5.
- Producer conveniences beyond builders: PROJ-11.

## Acceptance Criteria

### General (carried over from PROJ-4)
- [ ] AC-1: Given a profile, assertion definition, trust policy, evaluation request or fitness decision as a JSON tree or as bytes, when it is read, then the result is a `Validation` holding an immutable model or **all** violations; reading never throws for invalid input.
- [ ] AC-2: Given any object of this feature built with its builder, when `build()` is called, then exactly the checks of reading run, with the same codes and pointers; an invalid model object cannot be created.
- [ ] AC-3: Given a valid model, when it is converted back to a JSON tree, then the tree equals the tree it was read from (member order aside); absent optional members stay absent and no defaults are filled in (e.g. `allowedCoverage`, `evidenceAccess`).
- [ ] AC-4: Given the PROJ-4 member rules, then they apply to every object here: `MISSING_MEMBER`, `UNKNOWN_MEMBER` (except inside `parameters`, `parameterSchema` and `classification`), `WRONG_JSON_TYPE` (`null` is wrong except for `result` in the decision), `INVALID_ENUM_VALUE`, `EMPTY_ARRAY`, `DUPLICATE_LOCAL_ID`.
- [ ] AC-5: Given `specVersion` and `type`, then `specVersion` is exactly `0.3-draft` and `type` is exactly `FitnessProfile`, `AssertionDefinition`, `TrustPolicy`, `EvaluationRequest` or `FitnessDecision` respectively; a reader for one type given another type yields `INVALID_ENUM_VALUE` at `/type`.
- [ ] AC-6: Given a set-like array (`allowedIssuers`, `allowedMethods`, `allowedCoverage`, `allowedDefinitions`, `requiredExtensions`, requirement-result `reasons`), when it contains the same entry twice (compared as JSON), then `DUPLICATE_ENTRY` is reported at the second occurrence.
- [ ] AC-7: Given the new codes of this feature (`DUPLICATE_ENTRY`, `OPERATOR_NOT_ALLOWED` in a profile, `INVALID_RANGE`, `DEFINITION_FORM_MISMATCH`, `INVALID_SCHEMA`, `INVALID_KEY`, `DECISION_FORM_MISMATCH`, `INVALID_REASON_CODE`), then each is documented with its mapping to a specification reason code: `INVALID_VALUE` (provisional), as in PROJ-4.
- [ ] AC-8: Given several violations, then they are ordered by document position, then by code, and the same input always yields the same list.

### Fitness profile (§5)
- [ ] AC-9: Given a profile, then `id` is an absolute URI, `version` and `name` are non-empty strings (`INVALID_VALUE`), `purpose` has exactly `id` (absolute URI) and `description` (string), and `requirements` is a non-empty array with unique `id`s.
- [ ] AC-10: Given `classification`, then any JSON object is accepted (integer rule of PROJ-3 for numbers); any other JSON type is `WRONG_JSON_TYPE`.
- [ ] AC-11: Given a requirement, then it has exactly `id` (local identifier), `description` (string), `statement`, `condition` and optionally `evidence`; `statement` has exactly `definition` (`ArtifactRef`) and `parameters` (JSON object, PROJ-3 integer rule); `condition` has exactly `operator` (`eq`, `ne`, `lt`, `lte`, `gt`, `gte`) and `expected` (PROJ-3 typed value).
- [ ] AC-12: Given a condition whose operator is not allowed for the expected type (e.g. `lt` with `boolean`, `string` or `iri`), then `OPERATOR_NOT_ALLOWED` is reported at `/requirements/<i>/condition/operator`.
- [ ] AC-13: Given evidence constraints in a requirement, then `allowedIssuers` is a non-empty array of HTTPS URIs, `allowedMethods` a non-empty array of `ArtifactRef`s, `maxAssessmentAgeSeconds` a PROJ-3 duration, `allowedCoverage` an array (may be empty) of `complete` or `sampled`, and `evidenceAccess` `summary` or `retrievable`.
- [ ] AC-14: Given `requiredExtensions` in a profile, then it must be non-empty when present (§5.1, `EMPTY_ARRAY`); entries follow the PROJ-4 extension rules (AC-34–AC-35 there).

### Assertion definition (§7.1)
- [ ] AC-15: Given a definition, then `id` is an absolute URI, `version`, `name`, `assessedProperty` and `interpretation` are non-empty strings, `kind` is `test` or `measurement`, and `indeterminateCases` is an array of strings (may be empty).
- [ ] AC-16: Given `kind` `measurement`, then `valueType` (`boolean`, `decimal`, `integer`, `string`, `iri`) is required; given `kind` `test`, then `valueType`, `unit` and `range` must be absent; otherwise `DEFINITION_FORM_MISMATCH`.
- [ ] AC-17: Given `valueType` `decimal` or `integer`, then `unit` (absolute URI) is required; for other value types it must be absent; otherwise `DEFINITION_FORM_MISMATCH`.
- [ ] AC-18: Given `range`, then it has optionally `minimum` and `maximum`, each a string in the representation of `valueType` (§7.1, §4.2): a decimal string for `decimal`, an integer string for `integer`; the unit is the definition's `unit`. A bound that is not a string is `WRONG_JSON_TYPE`, one that violates the grammar is `INVALID_DECIMAL` / `INVALID_INTEGER_STRING` at its pointer; `minimum` greater than `maximum` (exact comparison) is `INVALID_RANGE`; `range` with `valueType` `boolean`, `string` or `iri` is `DEFINITION_FORM_MISMATCH`. _(Revised 2026-11-29: bounds were wrongly specified as typed value objects.)_
- [ ] AC-19: Given `parameterSchema`, then it must be a JSON object that is a valid JSON Schema draft 2020-12 document, checked against the metaschema without loading any remote `$ref`; otherwise `INVALID_SCHEMA` at `/parameterSchema` (with the metaschema's location in the message).
- [ ] AC-20: Given `requiredDetails`, `dependencies` and `dimension`, then `requiredDetails` is an object whose values are strings, `dependencies` an array of `ArtifactRef`s, and `dimension` an absolute URI.

### Trust policy (§8.2)
- [ ] AC-21: Given a trust policy, then `id` is an absolute URI, `version` a non-empty string, and `trustedIssuers` a non-empty array.
- [ ] AC-22: Given trusted-issuer entries, then each has exactly `issuer` (HTTPS URI), `keys` (non-empty) and `allowedDefinitions` (non-empty array of `ArtifactRef`s); two entries with the same `issuer` yield `DUPLICATE_ENTRY`.
- [ ] AC-23: Given a key entry, then it has exactly `id` (HTTPS URI, fragment allowed), `algorithm` (exactly `ES256`, otherwise `INVALID_ENUM_VALUE`) and `key`; key `id`s are unique across the whole policy (`DUPLICATE_ENTRY`).
- [ ] AC-24: Given `key`, then it must be a public P-256 JWK with exactly `kty` `EC`, `crv` `P-256`, `x` and `y`, each base64url without padding and decoding to exactly 32 bytes, and the point (x, y) must lie on the P-256 curve; otherwise `INVALID_KEY`.
- [ ] AC-25: Given a `key` that contains a private component `d`, then `INVALID_KEY` is reported at `…/key/d` with a message that a private key must never be part of a trust policy; other extra JWK members (`kid`, `use`, `alg`, `key_ops`) are `UNKNOWN_MEMBER`.
- [ ] AC-26: Given policy-level constraints, then `allowedMethods`, `maxAssessmentAgeSeconds`, `allowedCoverage` and `evidenceAccess` follow AC-13; `allowedIssuers` is not allowed in a policy (`UNKNOWN_MEMBER`).

### Evaluation request (§9)
- [ ] AC-27: Given a request, then `id` and `purpose` are absolute URIs, `subject` an asset binding and `scope` a scope object (PROJ-4), `profile` and `trustPolicy` `ArtifactRef`s, `evaluatedAt` a timestamp, and `reportResources` an array of `ArtifactRef`s (may be empty).
- [ ] AC-28: Given the same `ArtifactRef` twice in `reportResources`, then it is accepted (duplicates are accounted for during evaluation, §11); given two entries with the same `id` and different digests, then `INVALID_VALUE` at the later entry (§9, revised 2026-12-04).
- [ ] AC-29: Given `coverage` in a request, then `UNKNOWN_MEMBER` is reported (only reports carry coverage).

### Fitness decision (§11)
- [ ] AC-30: Given a decision, then `id` is an absolute URI, `request` an `ArtifactRef`, `evaluator` has exactly `id` (absolute URI) and `version` (non-empty string), `decidedAt` is a timestamp, `evaluationStatus` is `completed` or `error`, `result` is present and is `FIT`, `NOT_FIT`, `NOT_ASSESSABLE` or `null`, and `requirementResults`, `errors` and `limitations` (strings) are arrays.
- [ ] AC-31: Given `evaluationStatus` `completed`, then `result` must not be `null` and `errors` must be empty; given `error`, then `result` must be `null` and `errors` must have at least one entry; otherwise `DECISION_FORM_MISMATCH`.
- [ ] AC-32: Given an `errors` entry, then it has exactly `code` (reason code) and `message` (string).
- [ ] AC-33: Given a requirement result, then it has exactly `id` (local identifier, unique within the decision), `outcome` (`PASS`, `FAIL`, `UNKNOWN`, `CONFLICT`), `reasons` (non-empty array of reason codes), `acceptedTrace` and `excludedTrace`.
- [ ] AC-34: Given an `acceptedTrace` entry, then it has exactly `report` (HTTPS URI without fragment), `assertion` (local identifier) and `predicate` (`PASS` or `FAIL`); given an `excludedTrace` entry, then it has `report`, optionally `assertion`, and `reasons` (non-empty array of reason codes).
- [ ] AC-35: Given a reason code anywhere in a decision, then it must be a core code of the closed list of §11 or an implementation code `X_…`, otherwise `INVALID_REASON_CODE` (an E2 or E4 code: `UNSUPPORTED_EXTENSION`); every `reasons` array, and the `errors` of a decision, contain at least one listed code, otherwise `INVALID_REASON_CODE` at the array (revised 2026-12-04).
- [ ] AC-36: Given a requirement result whose `reasons` lack the code of its `outcome` (PREDICATE_SATISFIED, PREDICATE_VIOLATED, CONFLICTING_EVIDENCE, NO_ADMISSIBLE_EVIDENCE or UNSUPPORTED_DEFINITION) or contain the code of another outcome, then `INVALID_REASON_CODE` at `reasons`; an `outcome` that contradicts its traces, a `result` that contradicts the outcomes, or `decidedAt` before the request's `evaluatedAt` is not reported here (evaluation semantics; revised 2026-12-04).

### Extensions (§2.2, §4.5.1, §5.3.1, §5.4.1, §8.3, §9.1, §11)
- [ ] AC-37: Given extension fields together with a declaration in the object's `requiredExtensions`, then only `UNSUPPORTED_EXTENSION` for the declaration is reported, and the fields are not validated further: profile `acceptance`/`advisory` (E3), `allowedCoverage` containing `sampled` (E1), `evidenceAccess` `retrievable` (E2); policy `allowedCoverage` `sampled` (E1), `evidenceAccess` `retrievable` (E2), `allowNoCredentialStatus`/`maxStatusAgeSeconds` (E4); request `scope.kind` `selection` (E1), `verificationResources` (E5).
- [ ] AC-38: Given the same extension fields without a declaration, then `UNDECLARED_EXTENSION` is reported at the field.
- [ ] AC-39: Given `advisory` in a requirement result or `statusChecks` in a decision, then `UNSUPPORTED_EXTENSION` is reported at that member (decisions have no `requiredExtensions`).

### Conformance with the specification and quality
- [ ] AC-40: Given Appendix A.1, A.3, A.4 and A.5, when each is read, then it is valid, and converting it back gives the identical JSON tree.
- [ ] AC-41: Given the model types, then they are immutable and thread-safe, and the package(s) use no network, file system, clock or global mutable state; checking `parameterSchema` loads no remote resource.
- [ ] AC-42: Given each rule of §5, §7.1, §8.2, §9 and §11 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: Profile with `requirements: []` → `EMPTY_ARRAY`; with two requirements `"schema"` → `DUPLICATE_LOCAL_ID` at the second.
- EC-2: Requirement `condition` `{"operator": "ne", "expected": {"type": "boolean", "value": false}}` → valid.
- EC-3: Requirement with `evidence: {}` → valid (no constraint).
- EC-4: Profile `allowedCoverage: []` → valid here (no admissible coverage; consequence handled in evaluation).
- EC-5: Definition `kind` `measurement`, `valueType` `decimal`, `unit` missing → `DEFINITION_FORM_MISMATCH` at the definition; `range` `{"minimum": "1.0"}` with `valueType` `integer` → `INVALID_INTEGER_STRING` at `/range/minimum`; `range` `{"minimum": {"type": "decimal", "value": "1", "unit": "…/M"}}` (typed value object) → `WRONG_JSON_TYPE` at `/range/minimum`.
- EC-6: Definition `range` with `minimum` equal to `maximum` → valid.
- EC-7: `parameterSchema` `{"type": "strng"}` → `INVALID_SCHEMA`; `{"$ref": "https://example.org/s.json"}` → valid as a schema document, no network access.
- EC-8: Policy key with `x` of 31 or 33 bytes, padding `=`, or a point not on the curve → `INVALID_KEY`.
- EC-9: Policy key with `"crv": "P-384"` or `"kty": "RSA"` → `INVALID_KEY`.
- EC-10: Two trusted-issuer entries with different issuers but the same key `id` → `DUPLICATE_ENTRY`.
- EC-11: Request with `reportResources: []` → valid.
- EC-12: Decision `evaluationStatus` `error`, `result` `null`, `requirementResults: []`, one error → valid.
- EC-13: Decision without the `result` member → `MISSING_MEMBER`; `"result": null` with `completed` → `DECISION_FORM_MISMATCH`.
- EC-14: Reason code `predicate_satisfied`, `` (empty) or `MY_CUSTOM_CODE` → `INVALID_REASON_CODE`; `X_MY_CODE` next to a listed code → valid; `X_MY_CODE` alone → `INVALID_REASON_CODE` (revised 2026-12-04).
- EC-15: Profile `requiredExtensions: []` → `EMPTY_ARRAY` (unlike reports, where `[]` is accepted, §5.1 vs §4.1).

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`; reuses PROJ-3 and PROJ-4 building blocks and codes, does not reimplement them.
- JSON Schema checks use the library chosen in `docs/stack.md` (networknt, draft 2020-12) with remote `$ref` loading off.
- Specification ambiguities, linked in the code where the interim behaviour is implemented:
  - [off-specification#10](https://github.com/open-fitness-framework/off-specification/issues/10): unknown members are rejected (AC-4)
  - [off-specification#11](https://github.com/open-fitness-framework/off-specification/issues/11), extended for this feature: structure of `classification` (AC-10), no declaration mechanism for extension fields in decisions (AC-39), `requiredExtensions: []` in profiles vs. §4.1 (AC-14)
- If one of these issues is resolved differently before this feature is built, the factory asks in its issue instead of following this spec.

## Open Questions
- [ ] _none_

## Product Decisions
- All PROJ-4 conventions carry over unchanged: full round trip, unknown members rejected, extension handling, code mapping, only checks within one object (2026-11-28).
- One feature for five object types (about 42 criteria): the objects are simpler than the report, and splitting would add hand-offs without making review easier (2026-11-28).
- An operator not allowed for the expected type is checked in the profile, because §5.2 makes the profile invalid without needing another object; type and unit against the definition are checked during evaluation (2026-11-28).
- `parameterSchema` is checked against the JSON Schema 2020-12 metaschema, without remote `$ref` loading (2026-11-28).
- `classification` accepts any JSON object until the specification defines a structure (2026-11-28).
- Set-like arrays reject duplicates (`DUPLICATE_ENTRY`); `reportResources` does not, because duplicates are accounted for during evaluation (2026-11-28).
- Trust policy keys: exact public P-256 JWK, point on curve, a private component `d` gets an explicit `INVALID_KEY`; issuers and key IDs unique across the policy (2026-11-28).
- Decisions: status consistency is checked here; reason codes are checked for syntax only, since §11 lists examples and extensions add codes; `advisory` and `statusChecks` are `UNSUPPORTED_EXTENSION` because decisions cannot declare extensions (2026-11-28).
- Superseded in part by PROJ-16 (2026-11-28): the specification issues are decided; `requiredExtensions: []` is rejected with `EMPTY_ARRAY` in trust policies and requests too, `classification` is a free JSON object (§5.1) and decision extension members follow §11 (off-specification#10, #11).
- Revision 2026-11-29 (factory finding in issue #59): the bounds of a definition's `range` are strings in the representation of `valueType`, as §7.1 says and every example of the specification writes (`"range": {"minimum": "0", "maximum": "1"}`), not typed value objects. AC-18 and EC-5 revised, IDs unchanged; the reader, writer and tests are adjusted in the PROJ-12 pull request (2026-11-29).
- Revision 2026-12-04 (off-conformance validator cases, PROJ-14 there): reason codes are checked against the closed list of §11 (off-specification#26), with `X_` codes only next to a listed code and the outcome codes fitting the outcome (AC-35, AC-36, EC-14); `reportResources` entries with the same id must have the same digest (§9, off-specification#29; AC-28). E2 and E4 codes are `UNSUPPORTED_EXTENSION`, like `advisory` and `statusChecks`. Done as a direct pull request.
