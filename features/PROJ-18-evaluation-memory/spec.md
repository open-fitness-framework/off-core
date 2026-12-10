# PROJ-18: Memory per Verified Report in an Evaluation

**Status:** Planned
**Created:** 2026-12-10

Source: [off-core#89](https://github.com/open-fitness-framework/off-core/issues/89). The pull request of this feature closes it.

## Dependencies
- PROJ-9 (steps 1–5, `EvaluationPreparation`, `InventoryEntry`) and PROJ-10 (steps 6–8, `Evaluator`): this feature changes their code. PROJ-9 AC-26 is superseded in part by AC-1 and AC-2.
- PROJ-5 (`InMemoryResolver`, verified resolution), PROJ-6 (`ReportVerifier`, `VerifiedReport`), PROJ-7 (plug-in SPI `DefinitionPlugin`): used, not changed.
- PROJ-12 (specification examples as end-to-end tests) and PROJ-13 (conformance adapter, pinned `off-conformance` run): their expected outputs prove that decisions do not change.
- PROJ-2 (CI): the gate runs in `./mvnw -B verify` on Java 21 and 25.
- PROJ-20 (measurement run): builds on this feature. It reuses the shapes L and M and the two gate sets, adds five more sets and measures the smallest heap per set before and after this feature.

## Terms
- **MiB** is 1,048,576 bytes. A **600 MB heap** is a JVM started with `-Xmx600m`, the heap of the OVA's 1 GB container.
- **Resolved bytes** of an evaluation: the bytes of the profile, the trust policy and every distinct report, as `EvaluationLimits.maxTotalResolvedBytes` counts them.
- **Report summary**: what an inventory entry exposes about an authenticated report (AC-1).
- **Combined call**: the new call on `Evaluator` that returns the decision and the inventory of one run (AC-4). The factory chooses the names of the call and of the new types.
- **Used record**: a record of a report whose `definition` and `parameters` equal the `statement` of a requirement of the profile. **Unused record**: a record whose `definition` no requirement of the profile names.

## Test sets
All sets use `EvaluationLimits.DEFAULTS` and are generated at test time (AC-15). Common to all:

- 16 report JWS of the same size, signed with a test key by one issuer that the trust policy trusts for every definition used. The resolved bytes are at least 250 MiB and at most 256 MiB.
- A profile with 10 requirements, each with a different assertion definition. Every definition is supported with a test plug-in whose `checkRecord` reads every value in the record's `details`.
- Every used record is admitted and satisfies its requirement. Used records are spread evenly across the 10 requirements; every requirement has at least one.

Two record shapes:

- **L (large details):** 20 records per report. Each record's `details` is an object with one array of small objects (each at most 100 bytes of JSON, with one string and one integer member), sized so that the report reaches its size.
- **M (many records):** records of at most 1,100 bytes of JSON each (`parameters` at most 100 bytes, `details` at most 300 bytes), as many as the report size holds (about 11,000 per report).

Two sets (PROJ-20 adds L10, M100, EXCLUDED, QUARANTINED and DUPLICATES for the measurement run):

| Set | Shape | Content | Expected decision |
|-----|-------|---------|-------------------|
| L100 | L | every record is used | completed, `FIT` |
| M10 | M | every tenth record is used, the others are unused | completed, `FIT` |

**One evaluation** of a set is one combined call in a fresh JVM. That JVM's heap holds an `InMemoryResolver` with the request, the profile, the policy and all reports, and no other copy of the test data. The JVM runs with the JDK's default garbage collector and no memory option other than `-Xmx`. The evaluation **completes** when it returns the expected decision of the table and no `OutOfMemoryError` occurred.

## User Stories
- As a developer of the OVA I want one evaluation at off-core's default limit of 256 MiB to fit in the 600 MB heap of a 1 GB container, so that I can raise the OVA's limit from 64 MiB back to 256 MiB.
- As a developer of the OVA I want the decision and the report inventory from one call, so that every report is resolved, verified and parsed once and not twice.
- As an author of a definition plug-in I want `checkRecord` to receive the same record as before, so that my plug-in needs no change.
- As a developer of the OFC or the OFE I want `ReportVerifier` and `VerifiedReport` to stay as they are, so that verification outside an evaluation needs no change.

## Out of Scope
- A documented bound as a contract ("an evaluation holds at most N times its verified bytes").
- The measurement run: the smallest heap per set for seven sets, before and after, its workflow, the comparison with 0.2.0 and the measured ratios in the Javadoc of `EvaluationLimits`. That is PROJ-20.
- Passing M100 in a 600 MB heap. PROJ-20 measures it; whether to build for it is decided once the numbers exist and real reports show what issuers send.
- Any change of `ReportVerifier.verify`, `VerifiedReport`, the model records (`FitnessReportCredential`, `FitnessReport`, `AssertionRecord`) and their readers and builders, as far as their public API and behaviour go.
- Any change of the plug-in SPI (`DefinitionPlugin`, `ReportContext`).
- A new limit in `EvaluationLimits`, or another default.
- A pass/fail limit on run time. The QA report states the time the gate adds to `verify` (AC-20); PROJ-20 measures the wall time per set.
- Releasing 0.3.0 (PROJ-14 flow).
- The OVA: moving to 0.3.0, using the combined call, raising `OVA_EVALUATION_MAX_TOTAL_BYTES`. That is work in `off-evaluator` after 0.3.0 is released.
- Generating the conformance adapter's committed sample JWS at test time ([off-core#70](https://github.com/open-fitness-framework/off-core/issues/70)).

## Acceptance Criteria

### Report summary in the inventory
- [ ] AC-1: Given a prepared evaluation, then every inventory entry for an authenticated report (applicable, excluded in step 3 or 4, quarantined) exposes a report summary with exactly the `id` and the `issuer` of the authenticated credential; an entry excluded in step 2 has no summary; a duplicate names its primary's `ArtifactRef` as before.
- [ ] AC-2: Given the public API of the package `eval`, then no type reachable from `PreparationResult`, `PreparedEvaluation` or `InventoryEntry` gives access to payload bytes, a `VerifiedReport`, a `FitnessReportCredential` or an `AssertionRecord`.
- [ ] AC-3: Given any request, profile, policy and reports, then the inventory has the same entries in the same order as in off-core 0.2.0, each with the same `ArtifactRef`, state, reasons (codes and messages) and primary. The existing PROJ-9 tests pass with unchanged expected states and reasons; only their access to the report is adapted to the summary.

### Decision and inventory from one call
- [ ] AC-4: Given an evaluator and a pinned request, when the combined call is made with `requestRef`, `decisionId` and `decidedAt`, then it returns the decision, whose JCS bytes equal those of `Evaluator.evaluate` with the same arguments, and for a completed decision the inventory, which equals the inventory of `EvaluationPreparation.prepare` for the same request.
- [ ] AC-5: Given a combined call that ends in an error decision (`evaluationStatus` `error`), then the result holds the decision and no inventory. "No inventory" is distinguishable from the empty inventory of a request with an empty `reportResources` (PROJ-9 AC-11).
- [ ] AC-6: Given a resolver that counts its calls, when one combined call completes, then the request, the profile, the policy and every distinct report `ArtifactRef` were each resolved exactly once.
- [ ] AC-7: Given the combined call, then it checks its arguments and throws exactly as `Evaluator.evaluate` does (`decisionId` not an absolute URI, invalid `decidedAt`, `decidedAt` before `evaluatedAt`, resolver I/O error). `Evaluator.evaluate` and both `EvaluationPreparation.prepare` methods keep their signatures and behaviour.

### Unchanged behaviour
- [ ] AC-8: Given the same inputs, then every decision is byte-identical (JCS) to the decision of off-core 0.2.0. The tests of PROJ-10, PROJ-12 and PROJ-13 pass without a change to any expected decision, and the pinned `off-conformance` run (`.github/workflows/conformance.yml`) passes. The pull request's Conformance workflow checks the pinned run; the factory does not set it up or run it locally.
- [ ] AC-9: Given a plug-in that records its arguments and a report whose records carry `parameters` and `details`, when an evaluation calls `checkRecord`, then the record it receives equals (`equals`) the record that `FitnessReportCredential.read` gives for the same payload, `details` and `parameters` included as `JsonObject`, and the `ReportContext` equals `ReportContext.of` for that report.
- [ ] AC-10: Given `ReportVerifier.verify`, `VerifiedReport` and the model records, then their public API is unchanged and the tests of PROJ-4 and PROJ-6 pass without a change; `VerifiedReport.payloadBytes()` still returns the decoded payload of the JWS.
- [ ] AC-11: Given `EvaluationLimits`, then its members, its `with…` methods and its defaults (16 MiB per artifact, 10,000 `reportResources`, 256 MiB in total) are unchanged.

### Memory gate (part of `./mvnw -B verify`)
- [ ] AC-12: Given the set L100 (250 to 256 MiB of resolved bytes), when one evaluation runs in a JVM with a 600 MB heap, then it completes. The test is part of `./mvnw -B verify` (as an integration test, see Technical Constraints) and runs on Java 21 and 25 in CI.
- [ ] AC-13: Given the set M10 (250 to 256 MiB of resolved bytes), when one evaluation runs in a JVM with a 600 MB heap, then it completes. The test is part of `./mvnw -B verify` (as an integration test, see Technical Constraints) and runs on Java 21 and 25 in CI.
- [ ] AC-14: Given the two gate tests, when each is run 5 times in a row on Java 21, then all 10 runs pass (checked in QA; a gate that passes only sometimes counts as failed). On Java 25 they run in every CI build (AC-12, AC-13).
- [ ] AC-15: Given the test sets, then all reports, keys and requests are generated at test time; no report JWS and no private key is added to the repository.

### Measurement
- AC-16 to AC-19: moved to PROJ-20 (measurement run, its workflow and its failure rules).
- [ ] AC-20: Given the QA report of this feature, then it states, for each gate test, whether it passed at `-Xmx600m` and the time it adds to `./mvnw -B verify` on the factory machine. If a gate does not pass at 600 MB, the factory stops and asks in the issue with the smallest heap it found, before anything else is built (see "Accepted cost drivers").

### Documentation and version
- AC-21: moved to PROJ-20 (measured ratios in the Javadoc of `EvaluationLimits`).
- [ ] AC-22: Given the Javadoc of `Evaluator` and of the package `eval`, then they describe the combined call and the report summary. `docs/operations.md` describes the gate tests, including that `verify` needs about 1 GB of free memory for the forked JVM.
- [ ] AC-23: Given `CHANGELOG.md`, then `[Unreleased]` lists: under "Changed", marked as breaking, that inventory entries expose a report summary in place of `VerifiedReport`, with the replacement for `report().credential().id()`; under "Added" the combined call; under "Changed" the lower memory need: L100 and M10 complete in a 600 MB heap (PROJ-20 adds the measured ratios).
- [ ] AC-24: Given the POMs, then the development version is `0.3.0-SNAPSHOT` in all modules.
- [ ] AC-25: Given `./mvnw -B verify`, then all gates pass: format, Error Prone and NullAway, tests, coverage of at least 90 % lines and 85 % branches in `off-core`, javadoc.

## Edge Cases
- EC-1: A report excluded in step 2 (not found, digest mismatch, over the artifact limit, invalid signature, untrusted issuer, invalid payload, declared extension) → no summary; the decision names it by its `ArtifactRef` `id` or in `limitations`, as in 0.2.0 (PROJ-10 AC-10).
- EC-2: The same `ArtifactRef` twice in `reportResources` → resolved once (AC-6); the second entry is a duplicate of the first, as in 0.2.0.
- EC-3: A record with the definition of a requirement and other `parameters` → still listed with `PARAMETERS_MISMATCH` (PROJ-10); it is not an unused record.
- EC-4: A record for a requirement whose definition is not supported → still listed with `UNSUPPORTED_DEFINITION`.
- EC-5: An applicable report with unused records only → appears in no trace and is counted in "<N> submitted report(s) contained no record for any requirement." (PROJ-10 AC-12); its inventory entry has a summary.
- EC-6: Two authenticated reports with the same `issuer` and `id` whose payloads differ only in member order or whitespace → duplicates, not equivocation (PROJ-9 AC-21); payloads that differ in one value → quarantined (PROJ-9 AC-22).
- EC-7: An authenticated report excluded in step 3 or 4 that shares `issuer` and `id` with a different payload → both reasons, as in PROJ-9 AC-24.
- EC-8: A record without `details`, and one with `"details": {}` → the plug-in sees `null` and an empty object, as in 0.2.0.
- EC-9: The resolved bytes exceed `maxTotalResolvedBytes` → error decision `RESOURCE_LIMIT`; the combined call returns no inventory (AC-5).
- EC-10: Empty `reportResources` → completed decision and an empty inventory.
- EC-11: A plug-in that throws, or that keeps a reference to the record it received → the decision is as in 0.2.0 (PROJ-7); off-core does not rely on the plug-in releasing the record.
- EC-12: Several evaluations on one `Evaluator` at the same time → each result equals the result of running alone; the evaluator stays immutable and thread-safe if the resolver is.

## Load and limits
- **Expected load:** up to 10,000 `reportResources`, up to 16 MiB per report, up to 256 MiB of resolved bytes per evaluation (the defaults of `EvaluationLimits`). A service such as the OVA runs with a 600 MB heap in a 1 GB container and holds the resolved bytes itself while off-core evaluates.
- **Limits:**
  - one evaluation of 250 to 256 MiB completes in a 600 MB heap, the resolver's copy included, for L100 and M10 on every build (AC-12, AC-13);
  - run time has no limit; the QA report states what the gate adds to `verify` (AC-20).

## Technical Constraints
- The two gate tests run as integration tests (Maven Failsafe, phase `integration-test`): `./mvnw -B verify` runs them once, `./mvnw -B test` and `-DskipITs` do not. Each runs once per `verify`.
- Each gate run has a time limit of 10 minutes. A run that does not return within it is stopped and fails as "did not complete", naming the set and the time limit. The limit guards against a JVM that spends its time collecting garbage just below the heap it needs; it is not a criterion for speed.

## Open Questions
- [ ] None.

## Product Decisions
- **PROJ-18 commits to a fixed-heap test, not to a documented bound** (2026-12-10): the goal of off-core#89 is that the default 256 MiB fits in about 600 MB, and a test proves that directly. The measured ratios go into the Javadoc as measurements (PROJ-20).
  - Rejected: a documented bound as a contract, because it must hold for worst-case shapes, which forces a byte-backed record model, and it is hard to take back.
  - Rejected: measuring and taking only the cheap reductions, because 256 MiB in 600 MB would probably not be reached.
- **Inventory entries expose a report summary (`id`, `issuer`) in place of `VerifiedReport`** (2026-12-10): the full report in the inventory is what keeps the memory reachable, and the OVA reads only the report `id`. This is a breaking change of `InventoryEntry`, so the next release is 0.3.0.
  - Rejected: keeping `VerifiedReport` in the inventory with reduced content, because `payloadBytes()` and `credential()` would no longer mean what their Javadoc says, or the bytes would stay and the target be missed.
  - Rejected: removing the inventory from the public API, because it is a larger removal and the OVA builds its evaluation record from the inventory.
- **One call returns the decision and the inventory** (2026-12-10): the OVA needs both and today runs every evaluation twice. With the slim inventory the addition is small, and the OVA migrates to 0.3.0 once.
  - Rejected: leaving it to a later feature, because the OVA would touch the same code twice.
- **Four shapes are measured, two must pass** (2026-12-10): L100 and M10 must pass in 600 MB; M100 and L10 are measured and reported in PROJ-20. The numbers show what the worst case would cost before anyone builds for it.
  - Deferred: every record used in both shapes (M100 must pass), until the measurement exists and real reports show what issuers send. A trusted issuer with 16 MiB of small used records can still exhaust a 600 MB heap; the Javadoc says so (PROJ-20).
  - Rejected: only sets with mostly unused records, because large used `details`, the likely real case of a 16 MiB report, would not be covered.
- **The gate runs in `./mvnw -B verify`; the measurement runs on demand** (2026-12-10): `verify` is the project's gate, so a memory regression fails where every other regression fails. The measurement takes several minutes and runs through its own command and a manually started workflow (PROJ-20).
- **"Measured" means the smallest heap at which the evaluation completes, in steps of 32 MiB** (2026-12-10): it includes garbage-collector headroom and transient copies, which is what a service has to size for, and it gives a number also for a set that does not fit in 600 MB.
- **Sets of reports that are not applicable (excluded, quarantined, duplicates) must fit in 600 MB too, checked in the measurement run of PROJ-20, not in `verify`** (2026-12-10): they stress other code paths, but the gate shapes exercise the same retention code, and three more gate runs would lengthen every build.
- **Nothing else changes** (2026-12-10): decisions are byte-identical to 0.2.0; the plug-in SPI, `ReportVerifier`, `VerifiedReport`, the model records and `EvaluationLimits` stay as they are. How off-core holds a record until the plug-in call is the factory's decision.
- **No pass/fail limit on run time** (2026-12-10): timing on shared CI runners varies too much for a stable criterion. PROJ-20 reports the wall time per set, before and after.
  - Rejected: a hard limit such as "no set more than 1.5 times slower than 0.2.0", for the same reason.
- **The gate runs once per build and has a time limit** (2026-12-10): the gate stays in every later build, so its cost adds to every factory run. As integration tests it runs in `verify` only and not in `test` as well; the 10-minute limit stops a JVM that is collecting garbage just below its need instead of letting it run on.
  - Rejected: a time limit that fails a slow but completing run, for the reason under "No pass/fail limit on run time".
- **The factory leaves the pinned conformance run to the pull request's workflow** (2026-12-10): it needs a download of the suite, a token and uv; the workflow already runs it on every pull request.
- **The measurement run moves to PROJ-20** (2026-12-10): the first factory run of this feature ([off-core#92](https://github.com/open-fitness-framework/off-core/issues/92)) hit the 180-minute limit. The measurement (seven sets, a heap ladder in 32 MiB steps, three timed runs, twice for 0.2.0 and this build) and 20 gate runs on two JDKs need well over 100 runs of a fresh JVM on 256 MiB, on top of building the feature. This feature keeps the code change and the gate; PROJ-20 measures.
  - Changed: AC-14 repeats the gate 5 times on Java 21 only; Java 25 is covered by the CI matrix on every build, because the factory image has only JDK 21.
- **Version and follow-ups** (2026-12-10): the development version becomes `0.3.0-SNAPSHOT`; the release stays with PROJ-14. The pull request closes off-core#89. The OVA's move to 0.3.0 and a higher `OVA_EVALUATION_MAX_TOTAL_BYTES` is work in `off-evaluator`.

## Accepted cost drivers
- AC-12 "L100 completes in a 600 MB heap" (dominant): kept at 600 MB, because it is the goal of off-core#89 and the likely real case of a large report. If the gate cannot pass, the factory asks with the smallest heap it found (AC-20); 800 MB is the fallback to discuss then (2026-12-10).
- AC-16 "smallest heap in steps of 32 MiB for seven sets, before and after" (notable): moved to PROJ-20, so that the build of this feature fits one factory run (2026-12-10).
- AC-12 and AC-13 "the gate is part of `./mvnw -B verify` on Java 21 and 25" (notable, running cost): kept, because `verify` is the project's gate; a machine running it needs about 1 GB of free memory for the forked JVM (2026-12-10).
- AC-13 "M10 completes in a 600 MB heap" (notable): kept; unused records are dropped while a report is read, and there is no cheaper variant worth offering (2026-12-10).
