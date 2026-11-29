# QA Report: PROJ-10 Evaluation B – Matching, Admission, Outcomes, Decision (#55)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-29 · Java 21 (Java 25 runs in CI) · commit `88025f8`

## Result
**Production-ready:** Yes
- Acceptance criteria: 30 of 30 passed
- Edge cases: 10 of 10 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (one performance finding fixed during QA, see below)
- `./mvnw -B verify` green: 1241 tests in off-core (93 new in `eval`); coverage of off-core 98.7 % lines / 94.6 % branches, of the new classes `Evaluator` and `DecisionSteps` 98.7 % / 94.6 % (gates 90 / 85). spotless, Error Prone + NullAway, `-Werror` and javadoc pass.

## Acceptance criteria
- ✅ AC-1: `Evaluator.create(resolver, authorizedPolicies, definitions, limits, identity)`; null arguments → `NullPointerException`, empty policy set → `IllegalArgumentException`; the policy set is copied (`authorizedSetIsCopied`); one evaluator runs 16 concurrent evaluations with equal results (`reusableAndThreadSafe`).
- ✅ AC-2: `request`, `id`, `decidedAt`, `evaluator` are the caller's/configured values, `specVersion` `0.3-draft` (`headerMembers`); every decision in the tests goes through the PROJ-15 constructors, which validate it.
- ✅ AC-3: request not found and `DIGEST_MISMATCH` → `INVALID_REQUEST`; over the artifact limit and over the document limit → `RESOURCE_LIMIT`; invalid request bytes → `INVALID_REQUEST`; `result` null, `requirementResults` empty.
- ✅ AC-4: `decidedAt` one second before `evaluatedAt` → `IllegalArgumentException`; equal → valid (EC-9); null arguments → `NullPointerException`; relative `decisionId` and fractional `decidedAt` → `IllegalArgumentException`; an unreadable request is an error decision, not an exception.
- ✅ AC-5: `Jcs.write(decision)` read back with `FitnessDecision.read` gives an equal decision and the same bytes (`jcsRoundTrip`, also for error decisions and A.5).
- ✅ AC-6: profile and policy unresolvable → both PROJ-9 errors, same order, two standard limitations (`preparationErrors`).
- ✅ AC-7: exact definition plus JCS-equal parameters (other member order) match (`exactMatch`).
- ✅ AC-8: other parameters → `PARAMETERS_MISMATCH`; the exception for records matching another requirement holds (`exceptionForOtherRequirement`); records of other definitions are not listed.
- ✅ AC-9: unsupported definition → `UNKNOWN` `["UNSUPPORTED_DEFINITION"]`, records excluded with `UNSUPPORTED_DEFINITION`; no admission runs (an unauthorized record still shows only `UNSUPPORTED_DEFINITION`).
- ✅ AC-10: unauthenticated (`INVALID_SIGNATURE`, `REPORT_UNAVAILABLE`, `UNTRUSTED_ISSUER`) → every requirement, `ArtifactRef` id; authenticated (`SUBJECT_MISMATCH`, `EXPIRED`) → only requirements of its records' definitions, payload id; all PROJ-9 reasons in order; no `assertion`.
- ✅ AC-11: same `ArtifactRef` twice and JCS-equal payload with other bytes → one accepted entry, one sorted limitation line each.
- ✅ AC-12: two reports without a record of a required definition → "2 submitted report(s) contained no record for any requirement."; a report with only `PARAMETERS_MISMATCH` records is not counted.
- ✅ AC-13: `UNAUTHORIZED_DEFINITION`, `INVALID_VALUE` (out of range and missing details, once), `STALE_ASSESSMENT` in this order; `UNIT_MISMATCH`; `METHOD_NOT_ALLOWED`; plug-in `INCONCLUSIVE` and plug-in crash (`EXECUTION_ERROR`).
- ✅ AC-14: each excluded record carries `report`, `assertion` and all reasons, and contributes no value.
- ✅ AC-15: `earl:passed` → `true`, `earl:failed` → `false`, completed measurement → `value`.
- ✅ AC-16: all nine mappings (five test outcomes, four measurement statuses) as parameterized tests.
- ✅ AC-17: exact comparison: 0.98 ≥ 0.98 → PASS, 0.979999999999 → FAIL.
- ✅ AC-18: comparison type mismatch → `INVALID_VALUE`, unit mismatch → `UNIT_MISMATCH`, never `FAIL` (tested on `DecisionSteps.compare`; PROJ-7 prevents it end to end).
- ✅ AC-19: the same record PASS at gte 0.98 and FAIL at gte 0.995.
- ✅ AC-20: PASS / FAIL / CONFLICT with the fixed reasons.
- ✅ AC-21: six admitted/excluded records → `[NO_ADMISSIBLE_EVIDENCE, EXECUTION_ERROR, INCONCLUSIVE, INAPPLICABLE, NOT_EXECUTED]`; `STALE_ASSESSMENT` and plug-in reasons not repeated.
- ✅ AC-22: FIT, NOT_FIT (also FAIL + CONFLICT), NOT_ASSESSABLE (PASS + UNKNOWN, CONFLICT).
- ✅ AC-23: swapped profile order is kept, a third requirement named "a-first-by-name" stays last.
- ✅ AC-24: two fixed lines; unsatisfiable requirement (one cause and two causes joined with "; "); sorted duplicates; irrelevant count; error decisions only the two lines.
- ✅ AC-25: sorted by report, then assertion with entries without assertion first; equal keys ordered by reasons/predicate.
- ✅ AC-26: 27 orders (reversed, all rotations, 20 seeded shuffles) of a request with applicable, duplicate, excluded, quarantined and irrelevant reports give identical JCS except the request digest (another order is another request document).
- ✅ AC-27: identical bytes under tr-TR, ar-SA, th-TH (Thai digits), de-DE with three time zones; the source check of PROJ-9 (no network, files, clock, `Locale`, `String.format`, static mutable state) now covers the new classes too. Java 25 runs in CI.
- ✅ AC-28: A.1–A.4 (A.2 signed with TEST ONLY key 1, A.3 with its public key, A.6 definitions as own fixtures re-pinned in profile, policy and report) give exactly the JCS of A.5 with the caller's `request` and `id` (`DecisionAppendixATest`).
- ✅ AC-29: 25 tests in `DecisionSection15Test`, one per core case, display names `§15.1 Core: …`.
- ✅ AC-30: every test display name starts with the spec section; coverage gates hold.

## Edge cases
- ✅ EC-1: no reports → all `UNKNOWN` `NO_ADMISSIBLE_EVIDENCE`, `NOT_ASSESSABLE`.
- ✅ EC-2: FAIL + CONFLICT → `NOT_FIT`.
- ✅ EC-3: 0.99 and 0.985 against gte 0.98 → PASS, both accepted.
- ✅ EC-4: untested + stale passed → `UNKNOWN [NO_ADMISSIBLE_EVIDENCE, NOT_EXECUTED]`, stale record with `STALE_ASSESSMENT`.
- ✅ EC-5: record listed only at the requirement it matches.
- ✅ EC-6: `INVALID_SIGNATURE` at all three requirements; `SUBJECT_MISMATCH` only at the two of its definition.
- ✅ EC-7: quarantined variants each listed with `REPORT_ID_EQUIVOCATION`.
- ✅ EC-8: `UNAUTHORIZED_DEFINITION`, `STALE_ASSESSMENT` in this order.
- ✅ EC-9: `decidedAt` = `evaluatedAt` valid.
- ✅ EC-10: unsatisfiable methods → `UNKNOWN`, `METHOD_NOT_ALLOWED`, limitation line naming the requirement.

## Findings
- **Fixed during QA (performance):** matching first compared record and requirement parameters pairwise by writing JCS for every pair, plus a loop over all requirements for the §10.3 exception; with many requirements and records of one definition this grew quadratically in the number of requirements. Statements are now keyed once (definition + JCS text); a test with 61 requirements and 401 records of one definition (about 24,400 trace entries) runs in well under a second.
- **Note (not covered by the spec):** a trace `report` must be an HTTPS URI without fragment (PROJ-15), but a `reportResources` `id` may be any absolute URI. An unauthenticated report whose `ArtifactRef` id is e.g. `urn:…` or has a fragment cannot be named in a trace; to keep AC-2 (never throws) and §11 (every report accounted for) it gets an extra limitation line "Report <id> was excluded before matching (<reasons>) and cannot be named in a trace." after the AC-24 lines (`unnameableReport`). Flagged in the PR.
- **Note (spec wording):** AC-12 counts only *applicable* reports. An authenticated report excluded in steps 3/4 whose records use no required definition therefore appears in no trace and in no limitation line. Implemented as specified.

## Security
- Inputs are untrusted: no exception path from request, profile, policy or reports besides the documented caller errors; record values are only compared, never executed; plug-in crashes become `EXECUTION_ERROR`.
- No network, file system, clock or global mutable state; artifacts only through the resolver passed in.
- Quadratic work removed (see findings); everything else is linear in records × requirements.

## Automated tests
- Unit/integration (JUnit 5): `EvaluatorTest` (15), `DecisionAppendixATest` (1), `MatchingTest` (15), `RecordAdmissionTest` (19), `OutcomeTest` (12), `DeterminismTest` (6), `DecisionSection15Test` (25). E2E: none (library, no UI).

## Screenshots
None: library without UI.
