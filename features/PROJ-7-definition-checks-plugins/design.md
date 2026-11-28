# Design: PROJ-7 Assertion Definition Checks and Plug-in Interface

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core
|   +-- ViolationCode                + DEFINITION_ID_MISMATCH, PLUGIN_MISMATCH, UNRESOLVABLE_SCHEMA_REFERENCE,
|                                      NOT_FOUND, KIND_MISMATCH, SCHEMA_VIOLATION, VALUE_TYPE_MISMATCH,
|                                      OUT_OF_RANGE, MISSING_REQUIRED_DETAIL, PLUGIN_FAILURE, INCONCLUSIVE
+-- ...core.definition               (new, exported) §5.2, §6.3, §7.1 checks and the plug-in SPI
|   +-- DefinitionEntry              input: ArtifactRef + verified definition bytes + plug-in or "generic only"
|   +-- DefinitionDeclaration        input for the resolver convenience: ArtifactRef + plug-in or "generic only"
|   +-- SupportedDefinitions         the immutable set: build(entries) / resolve(resolution, declarations)
|   |                                → Validation; isSupported(ref), find(ref), supported() (sorted listing);
|   |                                checkRecord(record, context), checkRequirements(profile)
|   +-- SupportedDefinition          one entry of the set: ref, definition, plug-in or generic only
|   +-- RecordCheck                  result: Unsupported | Consistent | Excluded(problems)
|   +-- CheckedProfile               value of a valid requirement check: profile + unsupported requirements
|   +-- ReportContext                read-only context for plug-ins: subject, assessment, evidence items
|   +-- DefinitionPlugin             SPI: definition(), checkRecord(...), optional checkRequirement(...)
|   +-- DefinitionReasonCodes        documented mapping code → spec reason code for records / requirements
+-- ...core.definition.internal      (not exported)
|   +-- CompiledSchema               parameterSchema compiled once (networknt, 2020-12, no remote loading)
|   +-- SchemaReferences             finds $ref / $dynamicRef / $schema that cannot be resolved inside the schema
|   +-- Pointers                     resolves a JSON Pointer against a JSON tree (plug-in pointer check)
+-- ...core.model.internal
    +-- SchemaCheck                  shares its JSON-tree → Jackson conversion with the new package
```

## B) Data model
Nothing is stored beyond immutable values in memory:
- **Entry:** the `ArtifactRef`, a private copy of the definition bytes, an optional plug-in and a "generic only" flag. Entries with neither or both are allowed as input so that the set can report them (`INVALID_VALUE`).
- **Supported set:** a map from exact `ArtifactRef` (id + digest) to the parsed `AssertionDefinition`, its compiled parameter schema and its plug-in (or none). The listing is sorted by `id`, then digest value (Java string order, locale-independent).
- **Record check result:** "unsupported" (definition not in the set), "consistent", or "excluded" with all problems (`Violation`s with code, pointer relative to the record, English message), ordered by pointer, then code, then message.
- **Requirement check result:** a `Validation` of the profile. Valid: the profile plus the requirements whose definition is unsupported (in document order). Invalid: every violation over every requirement, at `/requirements/<i>/…`.

## C) Technical decisions
- **Building the set (AC-1 – AC-4, AC-7).** For each entry, in list order: the bytes are verified against the `ArtifactRef` digest (`DIGEST_MISMATCH`); then read with the PROJ-15 `AssertionDefinition` reader (its violations); then `id` compared with the `ArtifactRef` id (`DEFINITION_ID_MISMATCH`); then the plug-in/generic-only choice (`INVALID_VALUE`) and the plug-in's declared `ArtifactRef` (`PLUGIN_MISMATCH`); then schema references (`UNRESOLVABLE_SCHEMA_REFERENCE`) and compilation. A second entry with the same `ArtifactRef` gives `DUPLICATE_ENTRY`. Pointers are `/<entry index>` followed by the pointer inside the definition document (e.g. `/2/parameterSchema/properties/a/$ref`). Any violation makes the whole result invalid; all violations are returned.
- **Resolver convenience (AC-7).** `resolve(VerifiedResolution, declarations)` resolves each `ArtifactRef` through PROJ-5 verified resolution: `NotFound` → `NOT_FOUND`, `DigestMismatch` → `DIGEST_MISMATCH`, `ResourceLimit` → `RESOURCE_LIMIT`, each at `/<index>`. Verified bytes continue as in `build`.
- **No remote schema resources (AC-4, EC-6).** Before compiling, the schema tree is walked: every `$ref` and `$dynamicRef` string must be a fragment that resolves inside the same schema (`#`, `#/json/pointer` that exists, or `#name` matching an `$anchor`/`$dynamicAnchor`). Anything else (`https://…`, relative files, `urn:`) is `UNRESOLVABLE_SCHEMA_REFERENCE`. Values under `const`, `enum`, `default` and `examples` are data and are not walked. `$schema` must be absent or the draft 2020-12 dialect, because no other metaschema is loaded. The networknt registry is built with remote fetching off and English messages; the schema is compiled once per entry with its validators initialised at build time.
- **Record checks (AC-8 – AC-16).** Unsupported → `Unsupported`, nothing else runs. Otherwise collected: `KIND_MISMATCH` at `/kind`; `SCHEMA_VIOLATION` at `/parameters` + the instance location of each schema error, with the schema keyword location in the message (all kinds and statuses). Only for a completed measurement whose definition has a `valueType`: `VALUE_TYPE_MISMATCH` at `/value`; if the type matches, `UNIT_MISMATCH` at `/value` (exact string); if both match, `OUT_OF_RANGE` at `/value` against each present bound (inclusive, exact comparison from PROJ-3); and `MISSING_REQUIRED_DETAIL` at `/details` (or `""` when `details` is absent, following the `MISSING_MEMBER` convention) with the member name in the message. Problems are sorted by pointer, then code, then message. The plug-in runs only when there are no generic problems; a "generic only" entry ends there.
- **Requirement checks (AC-17 – AC-22).** For each requirement with a supported definition: `SCHEMA_VIOLATION` at `/requirements/<i>/statement/parameters…`; a `test` definition needs `expected.type` `boolean`, a `measurement` definition needs `expected.type` = `valueType` (no integer-to-decimal coercion), otherwise `VALUE_TYPE_MISMATCH` at `/requirements/<i>/condition/expected`; matching numeric types with a different unit → `UNIT_MISMATCH` at the same pointer. `range` is not compared with `expected`. Then the plug-in's requirement check, if the generic checks passed. Every one of these violations makes the profile invalid (`INVALID_PROFILE`); the fine-grained code is kept.
- **Plug-in SPI (AC-23 – AC-27).** `DefinitionPlugin` has `definition()` (one `ArtifactRef`), `checkRecord(record, definition, context)` and a default `checkRequirement(requirement, definition)` that returns no problems. Problems are plain `Violation`s with pointers relative to the record or requirement. The interface only returns problem lists, so a plug-in has no way to influence outcomes, condition results or decisions; all inputs are immutable records.
- **Plug-in safety (AC-24, AC-25, EC-10).** off-core checks every returned problem: record problems must use `INVALID_VALUE`, `UNIT_MISMATCH` or `INCONCLUSIVE`, requirement problems `INVALID_VALUE` or `UNIT_MISMATCH`, and the pointer must be `""` or resolve to an existing value in the object's JSON form. A thrown exception (including `StackOverflowError`), a `null` list or element, a wrong code or a pointer outside the object replaces the plug-in's result with one `PLUGIN_FAILURE` at the record (`""`) or the requirement (`/requirements/<i>`). The message names the plug-in's `ArtifactRef` and the exception class or the rejected problem. Other `VirtualMachineError`s (e.g. `OutOfMemoryError`) are not caught. An exception from `definition()` at build time is `PLUGIN_MISMATCH`.
- **Codes and their mapping (AC-29).** In `ViolationCode`: `KIND_MISMATCH`, `SCHEMA_VIOLATION`, `VALUE_TYPE_MISMATCH`, `OUT_OF_RANGE`, `MISSING_REQUIRED_DETAIL` → `INVALID_VALUE`; `UNIT_MISMATCH` → `UNIT_MISMATCH` (existing); `PLUGIN_FAILURE` → `EXECUTION_ERROR`; `INCONCLUSIVE` → `INCONCLUSIVE` (plug-in only). For requirements every code maps to `INVALID_PROFILE`; `DefinitionReasonCodes` states both mappings in one place. `DEFINITION_ID_MISMATCH`, `PLUGIN_MISMATCH`, `UNRESOLVABLE_SCHEMA_REFERENCE` and `NOT_FOUND` are configuration errors of the set and have no spec reason code.
- **§7.3 test plug-in (AC-27).** In test sources only. The example definition (height completeness) is created as a fixture with `requiredDetails` `presentRecords` and `eligibleRecords`. The plug-in checks: both counts are non-negative integer strings (else `INVALID_VALUE` at `/details/<name>`); `eligibleRecords` `"0"` → `INCONCLUSIVE` at `/value`; otherwise the value must equal `presentRecords / eligibleRecords` truncated downward to 12 decimal places, compared numerically (else `INVALID_VALUE` at `/value`).
- **Determinism and thread safety (AC-28, AC-30).** No clock, file system, network or static mutable state. The set and its compiled schemas are immutable after build; networknt validators are thread-safe once initialised. Messages use `Locale.ENGLISH`; ordering uses plain string comparison.

## D) Dependencies
- No new dependency. networknt `json-schema-validator` (already a runtime dependency since PROJ-15) compiles and runs the parameter schemas.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **Plug-in problems are `Violation`s** | **Alternative:** a dedicated restricted problem type or enum | **Trade-off:** one shared type for all problems; the allowed codes are checked at runtime, which AC-25 needs anyway (a plug-in returning a wrong code must be caught) (2026-11-28)
- **Context-dependent requirement mapping outside `ViolationCode`** | **Alternative:** separate `REQUIREMENT_*` codes | **Trade-off:** keeps the fine-grained code identical for records and requirements as AC-21 asks; the record mapping stays on the code, the requirement mapping (`INVALID_PROFILE`) is documented and offered by `DefinitionReasonCodes` (2026-11-28)
- **Pointers relative to the record or requirement, sorted as strings** | **Alternative:** pointers into the whole report | **Trade-off:** a record check does not know the record's index in the report; PROJ-10 prefixes them when it builds traces (2026-11-28)
- **Only fragment `$ref`s are resolvable** | **Alternative:** also allow references to an embedded `$id` | **Trade-off:** stricter than necessary for rare schemas, but trivially offline and deterministic; a schema author can always use `#/$defs/…` (2026-11-28)
- **§7.3 definition as own fixture** | **Alternative:** the published Appendix document | **Trade-off:** the appendix digest has no published document to pin, as noted in the review (2026-11-28)

## Implementation notes
- Built as planned: exported package `definition` (`SupportedDefinitions`, `SupportedDefinition`, `DefinitionEntry`, `DefinitionDeclaration`, `DefinitionPlugin`, `ReportContext`, `RecordCheck`, `CheckedProfile`, `DefinitionReasonCodes`) and `definition.internal` (`CompiledSchema`, `SchemaReferences`, `Pointers`). `SchemaCheck.toJackson` is now public so both packages share one conversion.
- 11 new `ViolationCode`s (59 in total): `NOT_FOUND`, `DEFINITION_ID_MISMATCH`, `PLUGIN_MISMATCH`, `UNRESOLVABLE_SCHEMA_REFERENCE`, `KIND_MISMATCH`, `SCHEMA_VIOLATION`, `VALUE_TYPE_MISMATCH`, `OUT_OF_RANGE`, `MISSING_REQUIRED_DETAIL`, `PLUGIN_FAILURE`, `INCONCLUSIVE`.
- A `parameterSchema` that passes the PROJ-15 metaschema check but that networknt cannot compile (e.g. `"pattern": "["`) is reported as `INVALID_SCHEMA` at build time.
- A networknt registry is created per compiled schema (no shared cache, so no global mutable state); messages use `Locale.ENGLISH`, paths are taken element by element from networknt's `NodePath`.
- Within one entry or one requirement, violations are ordered by pointer, then code, then message; entries and requirements keep list order (so `/10` follows `/9`).
- The §7.3 plug-in and its fixture definition live in the test sources (`HeightCompletenessPlugin`).
