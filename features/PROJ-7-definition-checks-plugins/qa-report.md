# QA Report: PROJ-7 Assertion Definition Checks and Plug-in Interface (#36)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · Java 21 (Java 25 runs in CI)

## Result
**Production-ready:** Yes
- Acceptance criteria: 31 of 31 passed
- Edge cases: 10 of 10 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 open (2 hardenings applied during QA, 2 observations)
- `./mvnw -B verify` green: 817 tests in off-core (80 new), coverage 99.0 % lines / 94.7 % branches (gates 90 / 85); spotless, Error Prone + NullAway, `-Werror`, javadoc, actionlint and the reproducible-JAR check pass.

## Acceptance criteria
- ✅ AC-1: entries with plug-in or "generic only" give a valid, immutable set (`SupportedDefinitionsTest.buildsSet`); entry bytes are copied (`entryAccessors`).
- ✅ AC-2: `DEFINITION_ID_MISMATCH` at `/<i>/id`; `DIGEST_MISMATCH` at `/<i>`; invalid definition → PROJ-15 codes (`MISSING_MEMBER`) and reader codes (`JSON_SYNTAX` with source position) prefixed with `/<i>`.
- ✅ AC-3: `DUPLICATE_ENTRY` at the second entry; `PLUGIN_MISMATCH` for another declared ref and for a throwing `definition()`; `INVALID_VALUE` for neither and for both.
- ✅ AC-4: `https://…`, relative file, `urn:`, missing local pointer, unknown anchor, malformed percent escapes, another `$schema` dialect, and a fragment `$ref` resolved against a nested `$id` → `UNRESOLVABLE_SCHEMA_REFERENCE`; a remote root `$id` with local refs builds and checks offline (`noRemoteLoading`). The networknt loader has remote fetching off.
- ✅ AC-5: supported only for exact `id` + digest; other digest or other version unsupported.
- ✅ AC-6: listing sorted by `id`, then digest value; each marked plug-in / generic only.
- ✅ AC-7: `SupportedDefinitions.resolve` with `InMemoryResolver`; `NOT_FOUND`, `DIGEST_MISMATCH`, `RESOURCE_LIMIT` per entry at `/<i>`.
- ✅ AC-8: unsupported definition → `Unsupported`, no problems.
- ✅ AC-9 / EC-4: `KIND_MISMATCH` at `/kind` for a test record on a measurement definition (plug-in not called) and vice versa.
- ✅ AC-10: `SCHEMA_VIOLATION` at `/parameters/<member>` (array indexes included) with keyword and schema location in the message; for test records and every measurement status.
- ✅ AC-11: `VALUE_TYPE_MISMATCH` and `UNIT_MISMATCH` (exact string, a trailing `/` differs) at `/value`.
- ✅ AC-12: below minimum / above maximum → `OUT_OF_RANGE`; `0`, `1`, `1.000` on the bounds accepted.
- ✅ AC-13: `MISSING_REQUIRED_DETAIL` at `/details` with the name in the message (at `""` when `details` is absent); not checked for `error`, `inconclusive`, `notExecuted`, `inapplicable`.
- ✅ AC-14: four generic problems reported, ordered by pointer then code; plug-in not called.
- ✅ AC-15: plug-in called exactly once after the generic checks pass.
- ✅ AC-16: consistent record → `Consistent`, no problems.
- ✅ AC-17: valid profile; requirements with an unsupported definition listed in `CheckedProfile.unsupported()`, not as violations.
- ✅ AC-18: `SCHEMA_VIOLATION` at `/requirements/1/statement/parameters/attribute`.
- ✅ AC-19: test definition with a `string` expected, measurement definition with a `boolean` expected → `VALUE_TYPE_MISMATCH` at `/requirements/<i>/condition/expected`; other unit for `decimal` and `integer` → `UNIT_MISMATCH`.
- ✅ AC-20: `expected` above the maximum / below the minimum → valid.
- ✅ AC-21: violations of all requirements returned; each maps to `INVALID_PROFILE` via `DefinitionReasonCodes.forRequirement`.
- ✅ AC-22: plug-in requirement problem added at `/requirements/<i>/…`; not called when generic checks fail.
- ✅ AC-23: `DefinitionPlugin` has `definition()`, `checkRecord(record, definition, ReportContext)` and default `checkRequirement(requirement, definition)`; both return `List<Violation>`.
- ✅ AC-24: allowed record codes and requirement codes pass through with their pointers.
- ✅ AC-25: thrown exception, wrong code, pointer outside the object (5 variants), `null` list, `null` problem → `PLUGIN_FAILURE` at `""` / `/requirements/<i>`; message names id, digest and exception class; `PLUGIN_FAILURE` → `EXECUTION_ERROR` for records.
- ✅ AC-26: the SPI only returns `List<Violation>`; all inputs are immutable records (evidence list unmodifiable).
- ✅ AC-27: §7.3 test plug-in (`HeightCompletenessPlugin`): `987/1000` → `0.987` and `0.98700` consistent, `2/3` → `0.666666666666` consistent, `0.666666666667` → `INVALID_VALUE /value`; non-integer-string counts → `INVALID_VALUE /details/…`; `eligibleRecords` `"0"` → `INCONCLUSIVE /value`.
- ✅ AC-28: repeated runs identical; identical under `de-DE`, `tr-TR`, `ar-SA`, `ja-JP-u-ca-japanese` and `Pacific/Kiritimati`; the compiled schema is the same instance across checks; Java 25 in CI.
- ✅ AC-29: mapping tested for every code (`DefinitionQualityTest`), documented in `ViolationCode` and `DefinitionReasonCodes`.
- ✅ AC-30: source check: no `java.net`, `java.nio.file`, `java.io.File`, `java.time`, clock calls, `ServiceLoader` or non-final static fields in `definition`; 200 parallel checks on one set give the expected results.
- ✅ AC-31: every test names its spec section in the display name; coverage gates hold.

## Edge cases
- ✅ EC-1 empty set · ✅ EC-2 only minimum (`9` out, `10` and a 23-digit value in) · ✅ EC-3 `error` status: only parameters checked · ✅ EC-4 see AC-9 · ✅ EC-5 `"0.980"` vs maximum `"0.98"` accepted, `0.9800000000001` out · ✅ EC-6 local `$ref`, anchors, `%20` pointer valid; `https://` rejected · ✅ EC-7 `integer` expected for `decimal` → `VALUE_TYPE_MISMATCH` · ✅ EC-8 empty plug-in list → consistent · ✅ EC-9 plug-in `INCONCLUSIVE` → excluded with `INCONCLUSIVE` · ✅ EC-10 `StackOverflowError` and `AssertionError` → `PLUGIN_FAILURE`; `OutOfMemoryError` propagates

## Bugs
- None open.
- **Hardening applied during QA:** a fragment `$ref` inside a subschema with its own `$id` passed the reference check (it exists in the root document) but networknt resolves it against the nested `$id`; compilation failed with `INVALID_SCHEMA`. It is now `UNRESOLVABLE_SCHEMA_REFERENCE` (`InternalChecksTest.nestedId`).
- **Hardening applied during QA:** a `$ref` cycle that never descends into the instance (`{"properties": {"q": {"$ref": "#/properties/q"}}}`) made networknt overflow the stack while validating a record that has `q`, so the error escaped `checkRecord`. Validation failures are now caught and reported as one `SCHEMA_VIOLATION` at the parameters (`refCycle`).

## Security
- No remote or file access: references outside the schema are rejected before compiling; networknt runs with remote fetching off. The source check guards the package.
- Plug-ins cannot escape: every `Throwable` except non-`StackOverflowError` `VirtualMachineError`s is caught; codes and pointers are validated; inputs are immutable.
- Observation (Low, not fixed): a `pattern` in a `parameterSchema` with catastrophic backtracking could make a record check slow. Definitions are explicitly declared, verified configuration of the implementer, not attacker input.
- Observation (Low, by design): only fragment references are resolvable, so a schema that references an embedded `$id` by URI is rejected although it would be resolvable offline. Authors can use `#/$defs/…`.

## Automated tests
- Unit: `SupportedDefinitionsTest` (18), `RecordCheckTest` (18), `RequirementCheckTest` (11), `DefinitionPluginTest` (12), `HeightCompletenessPluginTest` (4), `DefinitionQualityTest` (11), `InternalChecksTest` (6). No E2E framework (library), no UI, so no screenshots.
