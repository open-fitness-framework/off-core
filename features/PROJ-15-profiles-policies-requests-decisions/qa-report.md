# QA Report: PROJ-15 Profiles, Assertion Definitions, Trust Policies, Requests, Decisions (#24)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · **Base commit:** `f406ff3`, Java 21

## Result
**Production-ready:** Yes
- Acceptance criteria: 42 of 42 passed
- Edge cases: 15 of 15 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 open (1 observation, see below)
- `./mvnw -B verify` green: 630 tests in off-core (93 new), coverage 99.2 % lines / 94.8 % branches (gates 90 / 85); spotless, Error Prone + NullAway, javadoc, actionlint and the reproducible-JAR check pass.

## Acceptance criteria
- ✅ AC-1: all five types read from a tree or bytes into `Validation`; reader errors are passed through (`fromBytes`, `valid`, `appendixA3`, `appendixA4`, `appendixA5`); non-objects → `WRONG_JSON_TYPE ""`; nothing throws.
- ✅ AC-2: builders and `of(...)` for all 19 records write JSON and read it: same objects, same codes and pointers (`builder` test in every class); constructors throw `IllegalArgumentException` for invalid components.
- ✅ AC-3: A.1, A.3 (key on the curve), A.4, A.5 and variants with every optional member convert back to the identical tree; absent `allowedCoverage`/`evidenceAccess` stay absent, `allowedCoverage: []` stays `[]`.
- ✅ AC-4: `MISSING_MEMBER`, `UNKNOWN_MEMBER` (free inside `parameters`, `parameterSchema`, `classification`), `WRONG_JSON_TYPE` incl. `null` (only `result` may be `null`), `INVALID_ENUM_VALUE`, `EMPTY_ARRAY`, `DUPLICATE_LOCAL_ID`.
- ✅ AC-5: `specVersion` exact; each reader rejects another `type` with `INVALID_ENUM_VALUE` at `/type`.
- ✅ AC-6: `DUPLICATE_ENTRY` at the second occurrence for `allowedIssuers`, `allowedMethods` (also with object members reordered), `allowedCoverage`, `allowedDefinitions`, `requiredExtensions`, requirement-result `reasons`.
- ✅ AC-7: the 7 new codes and `OPERATOR_NOT_ALLOWED` documented in `ViolationCode` → `INVALID_VALUE` (`ViolationCodeMappingTest`, 45 codes in total).
- ✅ AC-8: document order then code (`FitnessProfileTest.order`); repeated, concurrent (8 threads) and locale-changed reads give equal results (`Proj15ConstraintsTest.deterministic`).
- ✅ AC-9: profile `id`, non-empty `version`/`name`, `purpose` exactly `id` + `description`, non-empty `requirements` with unique IDs.
- ✅ AC-10: `classification` any object (integer rule applies), other types `WRONG_JSON_TYPE`.
- ✅ AC-11: requirement, statement and condition members and formats.
- ✅ AC-12: `lt`/`lte`/`gt`/`gte` with `boolean`, `string`, `iri` → `OPERATOR_NOT_ALLOWED` at `…/condition/operator`.
- ✅ AC-13: evidence constraints (HTTPS issuers, non-empty sets, duration, coverage kinds, access level).
- ✅ AC-14: profile `requiredExtensions: []` → `EMPTY_ARRAY`; entries `UNSUPPORTED_EXTENSION`, `INVALID_URI`, `WRONG_JSON_TYPE`.
- ✅ AC-15: definition identity, non-empty descriptive members, `kind`, `indeterminateCases`.
- ✅ AC-16: measurement without `valueType` → `DEFINITION_FORM_MISMATCH ""`; test with `valueType`/`unit`/`range` → at the member.
- ✅ AC-17: numeric type without `unit` → at the definition; `unit` with boolean/string/iri → at `/unit`.
- ✅ AC-18: bound of another type or unit → at the bound; `range` with non-numeric type → at `/range`; `minimum > maximum` (exact, e.g. `0.30000000000000001 > 0.3`) → `INVALID_RANGE` at `/range`.
- ✅ AC-19: `{"type": "strng"}`, negative `minLength`, `required: "a"` → `INVALID_SCHEMA` at `/parameterSchema`, message names the metaschema location; remote `$ref`/`$dynamicRef`/`$schema` valid with no network access (`noNetwork` test records proxy lookups: none).
- ✅ AC-20: `requiredDetails` string values, `dependencies` as `ArtifactRef`s, `dimension` absolute URI.
- ✅ AC-21: policy `id`, non-empty `version`, non-empty `trustedIssuers`.
- ✅ AC-22: HTTPS `issuer`, non-empty `keys` and `allowedDefinitions`; repeated issuer → `DUPLICATE_ENTRY` at `/trustedIssuers/1/issuer`.
- ✅ AC-23: key `id` HTTPS with fragment, `algorithm` exactly `ES256`, key IDs unique within and across entries.
- ✅ AC-24: exact public P-256 JWK; 31/33 bytes, padding, `+`/`/`, non-canonical last character, leading space, coordinate ≥ p, point not on the curve → `INVALID_KEY`; the P-256 generator point is accepted.
- ✅ AC-25: `d` → `INVALID_KEY` at `…/key/d` with the "private key must never be part of a trust policy" message; `kid`, `use`, `alg`, `key_ops` → `UNKNOWN_MEMBER`.
- ✅ AC-26: policy-level constraints; `allowedIssuers` → `UNKNOWN_MEMBER`.
- ✅ AC-27: request members and formats.
- ✅ AC-28: the same `ArtifactRef` twice in `reportResources` is valid.
- ✅ AC-29: `coverage` in a request → `UNKNOWN_MEMBER`.
- ✅ AC-30: decision members; missing `result` → `MISSING_MEMBER`; invalid `result` → `INVALID_ENUM_VALUE` / `WRONG_JSON_TYPE`.
- ✅ AC-31: all four status/result/errors mismatches → `DECISION_FORM_MISMATCH` at `/result` or `/errors`.
- ✅ AC-32: errors entry exactly `code` (reason code) + `message`.
- ✅ AC-33: requirement result members, unique IDs, non-empty unique `reasons`.
- ✅ AC-34: accepted trace (HTTPS without fragment, local ID, `PASS`/`FAIL`), excluded trace (optional `assertion`, non-empty `reasons`, duplicates allowed).
- ✅ AC-35: `[A-Z][A-Z0-9_]*` in requirement reasons, excluded reasons and error codes; custom codes valid.
- ✅ AC-36: contradicting outcome/reasons and `decidedAt` in 1970 give no violation.
- ✅ AC-37: declared extension fields (profile E1/E2/E3, policy E1/E2/E4, request E1/E5) → only `UNSUPPORTED_EXTENSION` for the declaration.
- ✅ AC-38: the same fields undeclared → `UNDECLARED_EXTENSION` at the field (array entry for `sampled`).
- ✅ AC-39: `advisory` in a requirement result and `statusChecks` → `UNSUPPORTED_EXTENSION` at the member.
- ✅ AC-40: A.1, A.4, A.5 unchanged and A.3 with replaced `x`/`y` are valid and round-trip identically; the unchanged A.3 gives exactly `INVALID_KEY` at `/trustedIssuers/0/keys/0/key` (off-specification#17, decision in #24).
- ✅ AC-41: all 19 model types are records with unmodifiable collections; no static mutable fields in readers/writers; the model sources use no network, files, clock or reflection (existing scan covers the new files); the compiled metaschema is a read-only constant loaded from the classpath.
- ✅ AC-42: every test names its spec section in the display name; coverage gates hold.

## Edge cases
- ✅ EC-1 `requirements: []` → `EMPTY_ARRAY`; second `"schema"` → `DUPLICATE_LOCAL_ID` · ✅ EC-2 `ne` + boolean false valid · ✅ EC-3 `evidence: {}` valid · ✅ EC-4 profile `allowedCoverage: []` valid · ✅ EC-5 missing unit / range unit M vs KiloM → `DEFINITION_FORM_MISMATCH` · ✅ EC-6 minimum = maximum valid · ✅ EC-7 `strng` → `INVALID_SCHEMA`, remote `$ref` valid without network · ✅ EC-8 31/33 bytes, `=`, off-curve → `INVALID_KEY` · ✅ EC-9 `P-384`, `RSA` → `INVALID_KEY` · ✅ EC-10 same key ID in two entries → `DUPLICATE_ENTRY` · ✅ EC-11 `reportResources: []` valid · ✅ EC-12 error decision valid · ✅ EC-13 missing `result` / `null` with completed · ✅ EC-14 `predicate_satisfied`, `""` invalid, `MY_CUSTOM_CODE` valid · ✅ EC-15 profile `requiredExtensions: []` → `EMPTY_ARRAY`.

## Bugs
- None open.
- **Observation (Low, per spec):** an invalid regular expression in `pattern` (e.g. `"["`) inside `parameterSchema` is accepted, because the 2020-12 metaschema treats `format: regex` as an annotation. AC-19 asks only for the metaschema check; compiling patterns would be a PROJ-7 question.

## Security
- A private key (`d`) in a policy is rejected with an explicit message; no key material is logged.
- No network: the schema loader has remote fetching off; a test with remote `$ref`, `$dynamicRef` and `$schema` records no proxy lookup.
- Hostile input probed: catastrophic-backtracking pattern, self-referencing `$ref`, `1e99999999999`, schemas nested 70 levels (→ `RESOURCE_LIMIT`), coordinates ≥ p, NUL in reason codes: no exception, no hang.
- No secrets in code; the test fixture contains only a public key (the private key was never stored).

## Automated tests
- Unit: `FitnessProfileTest` (18), `AssertionDefinitionTest` (12), `TrustPolicyTest` (15), `EvaluationRequestTest` (6), `FitnessDecisionTest` (19), `Proj15ConstraintsTest` (3), `ViolationCodeMappingTest` (extended). E2E: not applicable (library).

## Screenshots
- None: library without UI.
