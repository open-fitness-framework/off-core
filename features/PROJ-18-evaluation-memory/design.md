# Design: PROJ-18 Memory per Verified Report in an Evaluation

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core, package eval
+-- InventoryEntry            (changed: report summary instead of VerifiedReport)
|   +-- ReportSummary         (new: id and issuer of an authenticated report)
+-- Evaluator
|   +-- evaluate              (unchanged signature and result)
|   +-- evaluateWithInventory (new: the combined call)
|   +-- EvaluationResult      (new: decision + inventory, or decision only for an error)
+-- EvaluationPreparation     (public prepare unchanged; internal run shared with the evaluator)
+-- ReportSteps               (steps 2-5: keeps per report only what later steps need)
+-- ReportFindings            (new, internal: steps 6-7 for one report, computed right after it is verified)
+-- DecisionSteps             (steps 6-8 over the findings instead of the full reports)

off-core tests
+-- gate: MemoryGateIT (Failsafe, 2 tests: L100, M10)
    +-- GateSets   generates keys, definitions, profile, policy, request and 16 report JWS into a temp folder
    +-- GateMain   runs in a fresh JVM with -Xmx600m: loads the folder into an InMemoryResolver,
                   makes one combined call, prints the decision status and result
```

## B) Data Model
Each inventory entry for an authenticated report now carries a **report summary**: the report `id` and the `issuer`, nothing else (AC-1, AC-2). Entries excluded in step 2 carry no summary; duplicates name their primary as before.

What the evaluation keeps per distinct report while it runs (internal, not reachable from the public API):
- the outcome of steps 2-4 (reason or summary and reasons of steps 3 and 4),
- a SHA-256 fingerprint of the payload's JCS form, used for duplicate/equivocation grouping (step 5) instead of the full payload text,
- the definitions of the profile its records use (for traces of excluded reports and the "no record for any requirement" line),
- for a report that passed steps 3 and 4: the trace entries per requirement it produces in steps 6 and 7 (accepted/excluded with reasons) and its non-decisive reasons.

Nothing is stored outside memory; nothing outlives the call.

## C) Technical Decisions
- **Evaluate each report's records directly after it is verified, then drop the parsed report.** Before, all verified reports (payload bytes and the full parsed credential) stayed reachable until the decision was built, which is what made 256 MiB of reports need several times that in heap. Now at most one parsed report is alive at a time; what stays is the small list of trace entries (AC-12, AC-13).
- **Matching and admission per report instead of per requirement.** The rules are the same (same checks, same plug-in calls with the same record and `ReportContext.of`), only the loop order is turned round. Trace entries are sorted at the end as before, outcomes depend only on the set of entries, so decisions stay byte-identical (AC-8, AC-9).
- **Findings of a report that later turns out to be a duplicate or quarantined are discarded** when step 5 has run over all reports, so the decision is as in 0.2.0 (AC-3, AC-8, EC-6).
- **Payload fingerprint instead of payload text for step 5:** two payloads count as equal when the SHA-256 of their JCS bytes is equal (as before, when JCS is impossible the raw bytes are hashed). Same grouping as 0.2.0 without keeping 12 MiB per report (AC-3).
- **The public `prepare` skips steps 6-7** (no profile-dependent work, same result as before); the combined call and `evaluate` share one internal run that does both, so every artifact is resolved once (AC-4, AC-6, AC-7).
- **Combined call returns a small result type** with the decision and an `Optional` inventory: empty for an error decision, an empty list for an empty `reportResources` (AC-5, EC-9, EC-10).
- **Gate in a forked JVM:** the Failsafe test generates the set into a temp folder in its own JVM and starts `java -Xmx600m` (no other memory option) with the test classpath; the child loads only the folder into an `InMemoryResolver`. The parent stops a child that runs longer than 10 minutes and fails with set name and limit (AC-12, AC-13, Technical Constraints). Keys are generated with `KeyPairGenerator` at test time (AC-15).

## D) Dependencies
- No new packages. `maven-failsafe-plugin` is already managed in the parent POM; it is now bound in `off-core` (needed by AC-12, AC-13 and the Technical Constraints).

## E) Backend Needed?
No, off-core is a library.

## F) Operations
- **New dependencies → health check:** none
- **New state → `state`:** none
- **New secrets (names only):** none
- **Feature flag:** none
- **Changed limits:** none in the library. `docs/operations.md` states that `./mvnw -B verify` now needs about 1 GB of free memory for the forked gate JVM (AC-22).

## G) Cost drivers
- **AC-12 L100 in a 600 MB heap:** forced the per-report processing and dropping of parsed reports; holding only one report's details at a time is what makes large used `details` fit · listed in the spec.
- **AC-13 M10 in a 600 MB heap:** unused records are never kept beyond the report they belong to · listed in the spec.
- **AC-12/AC-13 gate in every `verify` on Java 21 and 25:** about 1 GB of free memory and the gate time (QA report) on every build · listed in the spec.

## H) Consequences
At the load from the spec (256 MiB resolved bytes, 16 reports of 16 MiB):
- **Memory:** the resolver's copy plus one report's parse at a time plus small per-report findings; measured in QA against the 600 MB heap (limit: 600 MB, the OVA container).
- **Response time:** comparable to 0.2.0; one extra JSON parse per authenticated report for the JCS fingerprint (it was done before only for reports in a group, now for every authenticated report). The QA report states the gate time.
- **Storage growth:** none at runtime; the gate writes about 512 MiB of temporary files during `verify` and deletes them.
- **Running cost:** none; CI time grows by the gate time.

## Decision Log
- **Report summary record (`id`, `issuer`) in the inventory** | **Simpler alternative:** expose only the `id` as a `String` | **Why not enough:** AC-1 requires `id` and `issuer` (2026-12-10)
- **Per-report findings computed during step 2** | **Simpler alternative:** keep the payload bytes per report and parse again during the decision | **Why not enough:** 16 × 12 MiB of payloads next to the resolver's 256 MiB plus a parse leaves too little headroom in 600 MB (2026-12-10)
- **SHA-256 fingerprint of the JCS payload for step 5** | **Simpler alternative:** keep the JCS text of each payload as before | **Why not enough:** keeps up to 192 MiB alive for the whole run (2026-12-10)
- **Combined call returns `EvaluationResult` with `Optional` inventory** | **Simpler alternative:** return a nullable list | **Why not enough:** the project's API guide avoids nullable return values; `Optional` makes "no inventory" explicit (AC-5) (2026-12-10)
- **Gate data generated in the parent JVM, written to a temp folder** | **Simpler alternative:** generate inside the 600 MB child | **Why not enough:** the spec requires that the child's heap holds the resolver and no other copy of the test data; generation garbage would also distort the result (2026-12-10)
