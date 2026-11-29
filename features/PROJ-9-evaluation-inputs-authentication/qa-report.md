# QA Report: PROJ-9 Evaluation A – Inputs, Authentication, Subject, Time, Deduplication (#49)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-29 · Java 21 (Java 25 runs in CI) · commit `3550937`

## Result
**Production-ready:** Yes
- Acceptance criteria: 33 of 33 passed (AC-8 extension part and AC-17 see notes: implemented, not reachable with core inputs)
- Edge cases: 10 of 10 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (one Low finding fixed during QA, see below)
- `./mvnw -B verify` green: 1148 tests in off-core (116 new in `eval`); coverage of off-core 98.7 % lines / 94.6 % branches (gates 90 / 85). spotless, Error Prone + NullAway, `-Werror`, javadoc, actionlint and the reproducible-JAR check pass.

## Acceptance criteria
- ✅ AC-1: `EvaluationPreparation.prepare` takes request bytes or model, an `ArtifactResolver`, the authorized policy `ArtifactRef`s, `SupportedDefinitions` and `EvaluationLimits`; returns `EvaluationError` (non-empty `DecisionError` list) or `PreparedEvaluation`. Garbage bytes (`InputStepTest.garbageNeverThrows`), 300 mutated requests and 300 mutated JWS (`RobustnessTest`) never throw; model and bytes give equal results (`requestModel`); an empty authorized set is `IllegalArgumentException`; resolver I/O propagates as `OffException` (`resolverFailure`).
- ✅ AC-2: `EvaluationLimits.DEFAULTS` = `JsonLimits.DEFAULTS`, 16 MiB, 10,000, 256 MiB; immutable record with `with…` copies and range checks (`EvaluationLimitsTest`). The `eval` sources contain no `System.getenv`/`getProperty`, file or network access (`InventoryTest.noNetworkFilesClockOrGlobalState`).
- ✅ AC-3: request one byte over the document limit → only `RESOURCE_LIMIT`, resolver never called; reader depth limit → `RESOURCE_LIMIT`; 10,001 `reportResources` → `RESOURCE_LIMIT`, nothing resolved; limit taken from `EvaluationLimits` (`requestTooLarge`, `requestReaderLimit`, `tooManyReports`, `reportLimitFromLimits`).
- ✅ AC-4: invalid request → `INVALID_REQUEST`; declared extension → `UNSUPPORTED_EXTENSION`; both → both; profile and policy not resolved (recording resolver).
- ✅ AC-5: unauthorized `trustPolicy` → `POLICY_UNAVAILABLE`, policy never looked up; same digest/other id and same id/other digest are not authorized (`policyNotAuthorized`, `policyAuthorizationExact`).
- ✅ AC-6: policy not found, other bytes (digest mismatch), over the artifact limit, invalid → `POLICY_UNAVAILABLE`; declared extension → `UNSUPPORTED_EXTENSION`.
- ✅ AC-7: profile not found, digest mismatch, invalid, requirement violating a supported definition's `parameterSchema` (`SCHEMA_VIOLATION` in the message) → `INVALID_PROFILE`; over the artifact limit or a reader limit → `RESOURCE_LIMIT`; declared extension → `UNSUPPORTED_EXTENSION`.
- ✅ AC-8: purpose mismatch → `INVALID_REQUEST` naming `/purpose`. The extension-union rule is implemented and tested on its helper (`extensionUnion`); through the public API it cannot fail, because request, profile and policy declaring any extension are already rejected with `UNSUPPORTED_EXTENSION`.
- ✅ AC-9: the fixtures pin A.1/A.3 under `ArtifactRef` ids that differ from the documents' ids; no error (`artifactRefIdsMayDiffer`).
- ✅ AC-10: errors collected and ordered request, policy, profile, cross-checks; profile checked even when the policy is unauthorized; no cross-check unless both valid; messages name document, fine code and pointer (`severalErrors`, `policyAndProfileIndependent`, `crossCheckOnlyWhenBothValid`).
- ✅ AC-11: empty `reportResources` → prepared evaluation, empty inventory.
- ✅ AC-12: not found → `REPORT_UNAVAILABLE`, other bytes → `DIGEST_MISMATCH`, over the artifact limit → `RESOURCE_LIMIT` (`ReportAuthenticationTest`).
- ✅ AC-13: tampered signature, non-JWS, other key → `INVALID_SIGNATURE`; unknown kid, issuer not in the policy → `UNTRUSTED_ISSUER`; structural payload error → `INVALID_VALUE`; `validUntil` ≤ `validFrom`, malformed timestamp → `INVALID_TIME`; payload not JSON → `INVALID_VALUE`; JWS over the document limit → `RESOURCE_LIMIT`; signature failure wins over structure (`reasonOrder`, `signatureBeforeStructure`).
- ✅ AC-14: declared extension (E3), `credentialStatus` with E4 declared → `UNSUPPORTED_EXTENSION`; `credentialStatus` without E4 → `INVALID_VALUE`.
- ✅ AC-15: step 2 failures carry exactly one reason and no authenticated report; a wrong subject is not reported for an unauthenticated report (`stopAtFirstFailure`).
- ✅ AC-16: each of the five binding attributes differing → `SUBJECT_MISMATCH`; message names all differing attributes.
- ✅ AC-17: scope compared exactly; the core knows only `whole`, so report and request scopes always match (`scopeWholeMatches`). A differing scope cannot be built with valid core inputs (selection is E1); the comparison is in place for it.
- ✅ AC-18: before `validFrom` → `NOT_YET_VALID`; at `validFrom` valid; at/after `validUntil` → `EXPIRED`; one second before valid; no `validUntil` → no expiry.
- ✅ AC-19: `startedAt` > `endedAt`, `endedAt` > `issuedAt`, `issuedAt` > `evaluatedAt` → `INVALID_TIME`; several broken orders → one `INVALID_TIME` naming each.
- ✅ AC-20: `SUBJECT_MISMATCH, NOT_YET_VALID, INVALID_TIME` and `SUBJECT_MISMATCH, EXPIRED` in order; excluded entries keep the authenticated report; an assessment from 2000 stays applicable (no freshness).
- ✅ AC-21: same ref twice → second `Duplicate` of the first (also for an unavailable ref); JCS-equal payloads → primary first by digest value, equal digests → smaller id; repeated duplicate names the group primary (`DeduplicationTest`).
- ✅ AC-22: different payloads, same issuer and id → all quarantined `REPORT_ID_EQUIVOCATION`, including JCS-equal variants and repeated refs (EC-5).
- ✅ AC-23: forged variant → `INVALID_SIGNATURE`, the authenticated report stays applicable.
- ✅ AC-24: expired variant → `EXPIRED, REPORT_ID_EQUIVOCATION`; an excluded report still deduplicates.
- ✅ AC-25: same id from two issuers (second issuer with TEST ONLY key 2) → both applicable; `corrects` → both applicable.
- ✅ AC-26: every entry exactly once, request order, one state (`InventoryTest.everyEntryOnce` with applicable, duplicate, quarantined, excluded and a repeated unavailable ref).
- ✅ AC-27: total one byte over the limit → only `RESOURCE_LIMIT`; exactly the limit → prepared; counted per distinct report; also during step 1.
- ✅ AC-28: 137 of the 5,040 permutations of a 7-entry list plus the reversed order give identical states, reasons and primaries; listing follows the request.
- ✅ AC-29: equal results under 4 locales × 3 time zones; source check for clock, network, files, locale, mutable statics.
- ✅ AC-30: `ReportReasonCode.specName()` equals the spec codes plus `REPORT_UNAVAILABLE`, documented with off-specification#19; error codes are the five §11 input codes.
- ✅ AC-31: A.1–A.4 (A.3 with TEST ONLY key 1, A.2 signed with it, A.4 re-pinned to the actual bytes) → prepared evaluation, the one report applicable with key and kid of A.3 (`AppendixATest`).
- ✅ AC-32: `Section15Test`: old snapshot, different representation, `evaluatedAt` = `validUntil`, reordered/duplicated reports, equivocation, valid pass + invalidly signed fail, unsupported extension in profile and in policy, `corrects`; each display name starts with "§15.1".
- ✅ AC-33: every test display name starts with the spec section (§10.1, §10.2, §4.4, §6.1, §8.1, …); coverage gates hold.

## Edge cases
- ✅ EC-1: profile pinning the policy bytes → only `INVALID_PROFILE` errors.
- ✅ EC-2: resolver returns other bytes for the policy → `POLICY_UNAVAILABLE` (digest mismatch).
- ✅ EC-3: invalid policy and profile → both errors, no cross-check.
- ✅ EC-4: issuer not in the policy → `UNTRUSTED_ISSUER`, no part in deduplication.
- ✅ EC-5: three variants (two JCS-equal) → all quarantined.
- ✅ EC-6: variants differing in `validUntil` → both quarantined, the expired one also `EXPIRED`.
- ✅ EC-7: 10,000 entries processed, 10,001 → `RESOURCE_LIMIT`.
- ✅ EC-8: `issuedAt` = `evaluatedAt` valid.
- ✅ EC-9: `startedAt` absent → only `endedAt ≤ issuedAt ≤ evaluatedAt` checked.
- ✅ EC-10: no extensions anywhere → consistent.

## Bugs
- Fixed during QA (Low): the messages of the purpose and extension cross-checks and of an unauthorized policy did not name a JSON Pointer (AC-10); they now name `/purpose`, `/requiredExtensions` and `/trustPolicy`.

## Security
- No network, clock or file access in `eval`; artifacts only through the resolver passed in; every artifact read is capped by the per-artifact limit before parsing, and the total is capped.
- Keys only from the authorized policy; a key in the report or header is never used (PROJ-6). An unauthorized policy is never resolved.
- Hostile inputs (mutated requests and JWS, non-JSON payloads, oversized documents) end in errors or exclusions, never exceptions. Test keys are the published TEST ONLY keys.

## Automated tests
- Unit: 116 new tests in `org.openfitnessframework.off.core.eval` (`InputStepTest`, `ReportAuthenticationTest`, `SubjectTimeTest`, `DeduplicationTest`, `InventoryTest`, `Section15Test`, `AppendixATest`, `EvaluationLimitsTest`, `ResultTypesTest`, `RobustnessTest`). No E2E framework (library).

## Screenshots
None: library without UI.
