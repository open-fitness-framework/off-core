# Design: PROJ-16 Follow-up to the Specification Decisions

**Spec:** [spec.md](spec.md)

## A) What changes
```
off-core
+-- ...core.model.internal
|   +-- ReportReader      report body: `requiredExtensions: []` → EMPTY_ARRAY at /…/requiredExtensions
|   |                     extensionDeclarations(): always non-empty (flag removed); used by
|   |                     profile, trust policy and evaluation request
|   +-- ProfileReader, PolicyReader, DecisionReader, MediaTypes   documentation only
+-- ...core.model         FitnessReport, TrustPolicy, EvaluationRequest, TestResult, ResultReason,
|                         EvidenceItem, package-info: documentation only
+-- ...core.value         Uris, Durations, TypedValues: documentation only
+-- ...core.json          JsonNumbers: documentation only
+-- ...core               ViolationCode: mapping documented per §6.3, codes and mapping unchanged
```

## B) Behaviour
- One rule for all objects (§4.1 as changed by off-specification#16, point 7): `requiredExtensions` is omitted when no extension is needed; when present it is non-empty. `[]` gives `EMPTY_ARRAY` at the array's pointer, with the same message as for profiles.
- Builders run the reader on the equivalent JSON, so `requiredExtensions(List.of())` gives the same violation at the same pointer (EC-3); a record constructor throws `IllegalArgumentException`.
- Round trip: a valid model can no longer hold an empty list, so `toJson()` never writes `[]` (AC-5). The writers stay unchanged.
- The empty check comes before the element checks, so the other violations (`UNSUPPORTED_EXTENSION`, duplicates, `INVALID_URI`) are unchanged for non-empty arrays (AC-4). Reports keep `DUPLICATE_EXTENSION`, the other objects `DUPLICATE_ENTRY`.
- `UNDECLARED_EXTENSION` is independent of the empty check: an empty array declares nothing (EC-2 reports both).

## C) Documentation
- Every "interim"/"provisional" note about off-specification#7–#11 is replaced by the decided section and "decided in off-specification#N":
  - #7: §4.1 absolute URI with fragment (`Uris`)
  - #8: §4.2 `iri` values are ASCII URIs (`TypedValues`)
  - #9: §4.1 / §4.2 integer notation (`JsonNumbers`, `Durations`)
  - #10: §4.1 no undefined members (readers, `UNKNOWN_MEMBER`)
  - #11: §4.4/§6.2 field formats, §6.3 `result.reason` and the `INVALID_VALUE`/`INVALID_TIME` mapping, §6.4 `mediaType`, §5.1 `classification`, §11 extensions in decisions, §4.1 `requiredExtensions`
- `DecisionReader` documents §11: `advisory` and `statusChecks` are extension members a decision may carry only when its request declares the extension; off-core supports none and rejects them with `UNSUPPORTED_EXTENSION`.
- "provisional" for the extension identifiers E1–E5 (`Extensions`) stays (§2.2 wording).

## D) Tests
- Report, trust policy, request and profile tests: `[]` → `EMPTY_ARRAY` when read and built, with a §4.1 display name; non-empty and absent cases unchanged; EC-2.
- Test display names drop "provisional" in the mapping tests.

## E) Feature documents
- One "Superseded in part by PROJ-16" line in the Product Decisions of PROJ-3, PROJ-4 and PROJ-15; PROJ-4 AC-34 marked as superseded by PROJ-16 AC-1.

## F) Dependencies
None new.
