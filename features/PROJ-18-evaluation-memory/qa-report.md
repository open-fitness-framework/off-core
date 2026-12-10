# QA Report: PROJ-18 Memory per Verified Report in an Evaluation (#92)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-12-10 · Java 21 (OpenJDK 21.0.13; Java 25 runs in the CI matrix) · factory machine: 4 CPUs, 15 GB RAM

## Result
**Production-ready:** Yes
- Acceptance criteria: 21 of 21 testable criteria passed (AC-16 to AC-19 and AC-21 moved to PROJ-20; AC-8's pinned conformance run is checked by the pull request's Conformance workflow, not locally)
- Edge cases: 12 of 12 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (one performance finding fixed during the build, see "Findings")
- `./mvnw -B verify` green on Java 21 in 1 min 52 s: 1,456 unit tests in off-core (13 new), 2 gate tests (Failsafe), 124 + 4 tests in the adapter; coverage of off-core 98.8 % lines / 94.5 % branches (gates 90 / 85); Spotless, Error Prone + NullAway, `-Werror` and javadoc pass.

## Acceptance Criteria
- ✅ AC-1: applicable, step-3 excluded and quarantined entries carry `ReportSummary(id, issuer)` of the credential; a step-2 exclusion (invalid signature) has no summary; duplicates name their primary (`CombinedCallTest.summaries`, `DeduplicationTest`, `AppendixATest`).
- ✅ AC-2: a reflection walk over every public method's return type reachable from `PreparationResult`, `PreparedEvaluation`, `InventoryEntry` (all permitted subtypes) and `EvaluationResult` finds no `byte[]`, `VerifiedReport`, `FitnessReportCredential` or `AssertionRecord` (`noReportReachable`).
- ✅ AC-3: all PROJ-9 tests pass with unchanged expected states and reasons; only `AppendixATest` and `DeduplicationTest` changed their access to the report (`report().id()` instead of `report().credential().id()`, the key and kid are no longer exposed).
- ✅ AC-4: for a request with every kind of entry, the combined call's decision has the same JCS bytes as `evaluate`, and its inventory equals `prepare`'s (`combinedEqualsEvaluateAndPrepare`).
- ✅ AC-5: `RESOURCE_LIMIT` (total bytes), request not found and invalid request → error decision and `inventory()` empty; an empty `reportResources` → completed decision and `inventory()` = empty list (`errorHasNoInventory`, `requestErrorsHaveNoInventory`).
- ✅ AC-6: with a counting resolver, one combined call over 7 distinct reports (one listed twice) resolves request, profile, policy and every distinct report exactly once (`resolvedOnce`).
- ✅ AC-7: relative `decisionId`, fractional `decidedAt`, `decidedAt` before `evaluatedAt`, null arguments and a resolver I/O error throw exactly as `evaluate` does (`argumentChecks`); `evaluate` and both `prepare` methods keep signatures and all their tests.
- ✅ AC-8: all PROJ-10 (`eval` decision tests), PROJ-12 (`examples`) and PROJ-13 (adapter) tests pass without any change to an expected decision; the pinned `off-conformance` run is left to the pull request's Conformance workflow (Product Decision).
- ✅ AC-9: a recording plug-in on both definitions receives records equal to those `FitnessReportCredential.read` gives for the payload (with `parameters` and `details`) and a `ReportContext` equal to `ReportContext.of` (`pluginSeesSameRecord`).
- ✅ AC-10: `ReportVerifier`, `VerifiedReport` and the model records are not changed (no diff in `jose` or `model`); PROJ-4 and PROJ-6 tests pass unchanged.
- ✅ AC-11: `EvaluationLimits` is not changed; `EvaluationLimitsTest` passes.
- ✅ AC-12: L100 (253.3 MiB resolved) completes in a fresh JVM with `-Xmx600m`, `completed` / `FIT`, as Failsafe test `MemoryGateIT.l100` in `./mvnw -B verify`. Java 25: CI matrix.
- ✅ AC-13: M10 (253.3 MiB resolved) completes the same way (`MemoryGateIT.m10`).
- ✅ AC-14: both gates passed 5 times in a row on Java 21 (10 of 10 runs, table below).
- ✅ AC-15: the gate generates a fresh P-256 key (`KeyPairGenerator`), definitions, profile, policy, request and all 16 JWS at test time into a JUnit temporary folder; no JWS or key is added to the repository.
- ✅ AC-20: see "Measured Limits".
- ✅ AC-22: Javadoc of `Evaluator`, `EvaluationResult`, `ReportSummary`, `InventoryEntry` and package `eval` describe the combined call and the summary; `docs/operations.md` describes the gate, including about 1 GB of free memory for the forked JVM.
- ✅ AC-23: `CHANGELOG.md` `[Unreleased]`: "Added" the combined call; "Changed" the breaking summary change with the replacement `report().id()`, and the lower memory need (L100 and M10 in a 600 MB heap).
- ✅ AC-24: all three POMs at `0.3.0-SNAPSHOT`.
- ✅ AC-25: `./mvnw -B verify` green (see above).

## Edge Cases
- ✅ EC-1: step-2 exclusions have no summary; decisions name them as before (PROJ-10 AC-10 tests unchanged).
- ✅ EC-2: the same `ArtifactRef` twice is resolved once and listed as a duplicate (`resolvedOnce`).
- ✅ EC-3: `PARAMETERS_MISMATCH` unchanged (`MatchingTest`).
- ✅ EC-4: `UNSUPPORTED_DEFINITION` unchanged (`MatchingTest`).
- ✅ EC-5: an applicable report with only unused records is counted in the limitation line and has a summary (`DeterminismTest`, `combinedEqualsEvaluateAndPrepare`).
- ✅ EC-6: JCS-equal payloads with other bytes → duplicates; one differing value → quarantined (`DeduplicationTest`; step 5 now compares SHA-256 fingerprints of the JCS form).
- ✅ EC-7: step-3 excluded plus equivocation → both reasons (`DeduplicationTest`).
- ✅ EC-8: absent `details` → the plug-in sees `null`; `"details": {}` → an empty object (`pluginSeesSameRecord`).
- ✅ EC-9: total over `maxTotalResolvedBytes` → `RESOURCE_LIMIT`, no inventory (`errorHasNoInventory`).
- ✅ EC-10: empty `reportResources` → completed, empty inventory.
- ✅ EC-11: a throwing plug-in → `EXECUTION_ERROR` as before (`RecordAdmissionTest`); off-core keeps no reference to rely on.
- ✅ EC-12: 8 concurrent combined calls on one evaluator give equal results (`CombinedCallTest.concurrent`, `EvaluatorTest.reusableAndThreadSafe`).

## Measured Limits
Method: `MemoryGateIT` generates each set at test time (16 report JWS of 16,599,998 bytes each, signed with a fresh key; profile and policy; 253.3 MiB of resolved bytes in total; checked against 250–256 MiB by the test), writes it to a temporary folder and starts `java -Xmx600m -cp <test classpath> GateMain <folder>` with no other JVM option (default G1). The child loads the folder into an `InMemoryResolver`, makes one combined call and prints status, result and the call's wall time. Shapes are checked by `GateSetsTest`: L has 20 records per report, all used, each with one `details` array of objects ≤ 100 bytes; M has 10,500 to 12,000 records per report (checked; about 11,000) of ≤ 1,100 bytes (`parameters` ≤ 100, `details` ≤ 300), every tenth used.

| Set | Heap | Result | Child JVM (s) | Combined call (s) |
|-----|------|--------|---------------|-------------------|
| L100 | `-Xmx600m` | ✅ completed, FIT | 26–27 | 26 |
| M10 | `-Xmx600m` | ✅ completed, FIT | 14–15 | 13–15 |

- ✅ AC-12 / AC-13: both complete at 600 MB (limit: 600 MB heap). The smallest heap per set is measured in PROJ-20.
- ✅ AC-14: 5 runs in a row on Java 21, all passed:

| Run | L100 combined call (s) | M10 combined call (s) | `MemoryGateIT` (s) | Result |
|-----|------|------|------|--------|
| 1 | 26.3 | 13.4 | 46.3 | ✅ ✅ |
| 2 | 26.7 | 14.5 | 47.8 | ✅ ✅ |
| 3 | 24.8 | 13.7 | 45.5 | ✅ ✅ |
| 4 | 26.0 | 14.8 | 47.8 | ✅ ✅ |
| 5 | 26.5 | 13.7 | 47.0 | ✅ ✅ |

  Command per run: `./mvnw -B -Dtest=NONE -Djacoco.skip=true -Dspotless.check.skip=true -Dmaven.javadoc.skip=true verify -pl off-core` (only the gate), each run a new Maven build with newly generated sets and keys.

- **Time added to `./mvnw -B verify`** (AC-20): the Failsafe class `MemoryGateIT` takes 45–48 s (generation of both sets plus both child JVMs) on the factory machine; the whole `verify` took 1 min 52 s.

## Findings
- **Fixed during the build (performance, not a decision change):** the first M10 gate run took 57 s in the child JVM (87 s with `-Xmx3g`, so not a heap effect). A thread dump showed `TrustPolicies.requireRecordOf` scanning the report's records with deep `equals` for every admitted record, quadratic in the number of records. It now looks for the identical record first and falls back to `equals`; M10 dropped to 15 s. The behaviour (the `IllegalArgumentException` for a record of another report) is unchanged.

## Security
- No findings. The gate writes generated data only to a JUnit temporary folder and deletes it; no key, JWS or secret is committed. The inventory exposes less than before (no payload or key).

## Automated Tests
- Unit: `CombinedCallTest` (10 tests: AC-1, AC-2, AC-4–AC-7, AC-9, EC-2, EC-8–EC-10, EC-12), `GateSetsTest` (3 tests: set shapes, plug-in) · Integration (Failsafe): `MemoryGateIT` (AC-12, AC-13) · no E2E (library).

## Screenshots
None: off-core is a library without UI.
