# PROJ-10: Evaluation B – Matching, Admission, Outcomes, Decision

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-9 (prepared evaluation: validated inputs and report inventory, or an evaluation error): must be merged before this feature is built; transitively PROJ-5 to PROJ-8 and PROJ-15.
- PROJ-3 (condition comparison), PROJ-5 (JCS parameter equality, JCS output), PROJ-7 (record checks, supported definitions), PROJ-8 (definition authorization, effective constraints, admission), PROJ-15 (`FitnessDecision` model and builder).
- Followed by PROJ-11 (producer helpers), PROJ-12 (examples and guides end to end), PROJ-13 (adapter `evaluate`).

## User Stories
- As a developer of the OVA I want one call that turns an evaluation request into a `FitnessDecision`, deterministically and without network or clock, so that the same inputs give the same decision in every component.
- As a data user I want each requirement's outcome explained by the reports and records that decided it and by every record that was excluded, with reasons, so that I can trust or challenge the decision.
- As an auditor I want every submitted report accounted for and the decision's bounds stated in `limitations`, so that a FIT is never mistaken for more than it claims.
- As the `off-conformance` suite I want every core case of §15.1 to produce the specified outcome, byte-identically for any report order.

## Out of Scope
- Steps 1–5 (inputs, authentication, subject, time, deduplication): PROJ-9.
- Extensions: E3 acceptance expressions and advisory requirements, E4 `statusChecks`, E1 sampled coverage, E2 retrievable evidence, E5 portable replay.
- Signing decisions; using a decision as a report (§11).
- RDF/EARL export of decisions (§10.4 mapping is informative here).
- Discovery of further reports; the evidence set is the submitted one.

## Acceptance Criteria

### Façade (§10, §11)
- [ ] AC-1: Given an `Evaluator` created with a resolver, a non-empty set of authorized trust policy `ArtifactRef`s, the supported definitions (PROJ-7), `EvaluationLimits` (PROJ-9) and the evaluator identity (`id` absolute URI, non-empty `version`), then it is immutable, thread-safe and can run any number of evaluations.
- [ ] AC-2: Given `evaluate(requestRef, decisionId, decidedAt)`, then the result is always a valid `FitnessDecision` (PROJ-15) with `request` = `requestRef`, `id` = `decisionId`, `decidedAt` = `decidedAt`, `evaluator` = the configured identity, `specVersion` `0.3-draft`; no exception is thrown because of the request, profile, policy or reports.
- [ ] AC-3: Given a `requestRef` that is not found, has a `DIGEST_MISMATCH` or exceeds a limit, then the decision has `evaluationStatus` `error` with `INVALID_REQUEST` (or `RESOURCE_LIMIT`), `result` `null`, empty `requirementResults`.
- [ ] AC-4: Given a readable request whose `evaluatedAt` is later than `decidedAt`, then `IllegalArgumentException`; given null arguments or a `decisionId` that is not an absolute URI, then `NullPointerException` / `IllegalArgumentException`.
- [ ] AC-5: Given a decision, then its JCS bytes (PROJ-5) are available, and reading them back (PROJ-15) gives an equal decision.

### Evaluation errors (§10.1, §11)
- [ ] AC-6: Given PROJ-9 returns an evaluation error, then the decision has `evaluationStatus` `error`, `result` `null`, `errors` exactly as returned by PROJ-9 (same order), `requirementResults: []` and `limitations` with only the two standard lines (AC-24).

### Matching (step 6, §5.2, §10.3)
- [ ] AC-7: Given a requirement and the applicable reports of the inventory, then a record matches when its `definition` equals the requirement's `statement.definition` (same `id` and digest) and its `parameters` are JCS-equal to `statement.parameters`.
- [ ] AC-8: Given a record with the same `definition` but other `parameters`, then it is listed in the requirement's `excludedTrace` with `PARAMETERS_MISMATCH`, unless it exactly matches another requirement of the same profile; records with another `definition` are not listed.
- [ ] AC-9: Given a requirement whose definition is not supported (PROJ-7), then its outcome is `UNKNOWN` with reasons `["UNSUPPORTED_DEFINITION"]`, and its matching records are listed in `excludedTrace` with `UNSUPPORTED_DEFINITION`; no admission or comparison happens for it.
- [ ] AC-10: Given a report excluded or quarantined by PROJ-9, then it is listed once, without `assertion` and with all its PROJ-9 reasons, in the `excludedTrace` of the **affected** requirements (§11): if the report was authenticated, the requirements whose `statement.definition` equals the `definition` of at least one of its records; if it was not authenticated (its content cannot be trusted), every requirement. `report` is the payload `id` if the report was authenticated, otherwise the `id` of its `ArtifactRef`.
- [ ] AC-11: Given duplicates (PROJ-9), then they appear in no trace, and `limitations` contains "Report <ArtifactRef id> is a duplicate of <ArtifactRef id> and was counted once." for each.
- [ ] AC-12: Given applicable reports with no record matching any requirement (neither exact nor `PARAMETERS_MISMATCH`), then they appear in no trace, and `limitations` contains "<N> submitted report(s) contained no record for any requirement." once.

### Admission (step 7, §5.3, §7.1, §8.2, §10.3)
- [ ] AC-13: Given a matching record of an applicable report and a requirement with a supported definition, then definition authorization (PROJ-8), the record checks (PROJ-7) and the admission check under the requirement's effective constraints and `evaluatedAt` (PROJ-8) all run, and **all** their reasons are collected in this order.
- [ ] AC-14: Given any such reason, then the record is listed in `excludedTrace` with `report`, `assertion` and all reasons, and contributes no value.
- [ ] AC-15: Given an admitted record, then a test with `earl:passed` supplies `true` and `earl:failed` `false` (type `boolean`), and a completed measurement supplies its `value`; these are decisive.
- [ ] AC-16: Given an admitted non-decisive record, then it is listed in `excludedTrace` with: `earl:cantTell` with reason `EXECUTION_ERROR` → `EXECUTION_ERROR`; `earl:cantTell` with `INCONCLUSIVE` or without reason → `INCONCLUSIVE`; `earl:inapplicable` → `INAPPLICABLE`; `earl:untested` → `NOT_EXECUTED`; measurement `error` → `EXECUTION_ERROR`, `inconclusive` → `INCONCLUSIVE`, `notExecuted` → `NOT_EXECUTED`, `inapplicable` → `INAPPLICABLE`.
- [ ] AC-17: Given a decisive record, then its value is compared with the requirement's `condition` (PROJ-3, exact arithmetic), and it is listed in `acceptedTrace` with `report`, `assertion` and `predicate` `PASS` (condition holds) or `FAIL`.
- [ ] AC-18: Given a comparison that yields a type or unit mismatch (defensive; prevented by PROJ-7), then the record is excluded with `INVALID_VALUE` or `UNIT_MISMATCH`, never counted as `FAIL`.
- [ ] AC-19: Given the same record matching two requirements, then it is evaluated independently for each.

### Outcomes and aggregation (step 8, §10.4, §10.5)
- [ ] AC-20: Given a requirement's accepted predicates, then: ≥ 1 PASS and no FAIL → `PASS` with `["PREDICATE_SATISFIED"]`; ≥ 1 FAIL and no PASS → `FAIL` with `["PREDICATE_VIOLATED"]`; both → `CONFLICT` with `["CONFLICTING_EVIDENCE"]`.
- [ ] AC-21: Given no accepted predicate and a supported definition, then `UNKNOWN` with reasons `NO_ADMISSIBLE_EVIDENCE` followed by the distinct non-decisive reasons of admitted records (`EXECUTION_ERROR`, `INCONCLUSIVE`, `INAPPLICABLE`, `NOT_EXECUTED`, in this order, each once); exclusion reasons of the trace are not repeated.
- [ ] AC-22: Given the requirement outcomes, then all `PASS` → `FIT`; any `FAIL` → `NOT_FIT`; otherwise → `NOT_ASSESSABLE`; `evaluationStatus` `completed`, `errors` empty.
- [ ] AC-23: Given a completed evaluation, then `requirementResults` has exactly one entry per profile requirement, in profile order.

### Limitations, determinism (§11)
- [ ] AC-24: Given any decision, then `limitations` starts with "Submitted-only evidence set; no discovery was performed." and "No revocation channel was checked."; for completed evaluations they are followed by one line per requirement with unsatisfiable constraints (PROJ-8) – "Requirement <id>: <cause>; no evidence can be admitted." – in profile order, then the duplicate lines (AC-11, sorted), then the line of AC-12.
- [ ] AC-25: Given trace entries, then they are sorted by `report`, then by `assertion` (entries without `assertion` first); `reasons` within an entry follow the fixed order of AC-10/AC-13 (PROJ-9 reasons, then authorization, record checks, admission) or AC-16.
- [ ] AC-26: Given any permutation of `reportResources`, then the decision's JCS bytes are identical.
- [ ] AC-27: Given the same inputs, then the decision is byte-identical on Java 21 and 25, with any locale and time zone; the package(s) use no network, no clock and no global mutable state.

### Conformance (§15.1, Appendix A)
- [ ] AC-28: Given Appendix A.1, A.2 (signed with a test key), A.3 (with the matching key, authorized) and A.4, with the evaluator identity of A.5 (`https://city.example/off-evaluator`, `0.3.0`) and `decidedAt` `2026-11-28T12:00:03Z`, then the decision equals Appendix A.5 in every member except `request` and `id`, which are the caller's values (the digest of the test request differs from A.5).
- [ ] AC-29: Given each core case of §15.1, then the decision has the specified outcome; each case is one test whose display name names §15.1 and the case: no matching report; 0.987 vs. minimum 0.98; 0.987 vs. 0.995; 0.979999 displayed as 98 %; validator crash; old snapshot or different representation; schema version differs; same definition, different parameters; valid pass and valid fail; valid pass and invalidly signed fail; only an untrusted issuer; old assessment reissued today; inaccessible supplementary evidence under summary; `evaluatedAt` equals `validUntil`; age equals the maximum; FAIL and UNKNOWN; reordered or duplicated reports; equivocation; unsupported definition; invalid operator; inapplicable/untested; completed measurement without EARL outcome; unsupported extension in profile or policy; measurement execution failure; `corrects`.
- [ ] AC-30: Given each rule of §10.3–§10.5 and §11 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: Request with empty `reportResources` → every requirement `UNKNOWN` (`NO_ADMISSIBLE_EVIDENCE`), result `NOT_ASSESSABLE`.
- EC-2: One requirement FAIL, another CONFLICT → `NOT_FIT`.
- EC-3: Two admitted measurements 0.99 and 0.985 against `gte 0.98` → both PASS → `PASS` (differing values that both satisfy do not conflict).
- EC-4: Admitted `earl:untested` and an excluded stale `earl:passed` → `UNKNOWN` with `["NO_ADMISSIBLE_EVIDENCE", "NOT_EXECUTED"]`; the stale record in `excludedTrace` with `STALE_ASSESSMENT`.
- EC-5: Record matching requirement A exactly and having the same definition as requirement B with other parameters → listed for A only (no `PARAMETERS_MISMATCH` at B).
- EC-6: Report excluded with `INVALID_SIGNATURE` and a profile with three requirements → the report appears in all three `excludedTrace`s (not authenticated). A report excluded with `SUBJECT_MISMATCH` whose records use only the definitions of two of the three requirements → it appears in those two `excludedTrace`s only (guide *Checking INSPIRE conformity of a road network*, decision for snapshot 2).
- EC-7: Quarantined variants → each listed with `REPORT_ID_EQUIVOCATION` (and their other reasons) in the `excludedTrace` of the requirements its records' definitions affect.
- EC-8: A record excluded for `UNAUTHORIZED_DEFINITION` and `STALE_ASSESSMENT` → both reasons, in that order.
- EC-9: `decidedAt` equal to `evaluatedAt` → valid.
- EC-10: Profile with a requirement whose effective methods are unsatisfiable → that requirement `UNKNOWN`, its records excluded with `METHOD_NOT_ALLOWED`, and a limitation line naming the requirement.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`: `Evaluator.evaluate` is the entry point; evaluation never throws because of inputs.
- Reuses PROJ-3, PROJ-5, PROJ-7, PROJ-8, PROJ-9 and PROJ-15; does not reimplement them.
- Test fixtures for §15.1 use the test keys of PROJ-6 and the test plug-in of PROJ-7; the open points on example keys and reason codes are tracked in off-specification#17, #18 and #19.

## Open Questions
- [ ] _none_

## Product Decisions
- `Evaluator` is configured once (resolver, authorized policies, supported definitions, limits, identity); `evaluate` takes the request as `ArtifactRef`, plus `decisionId` and `decidedAt` from the caller; no clock, no generated ids (2026-11-28).
- `decidedAt` before `evaluatedAt` is a caller error (`IllegalArgumentException`), not an evaluation error (2026-11-28).
- Reports excluded before matching appear in the `excludedTrace` of the affected requirements without `assertion`; duplicates and reports without matching records are accounted for in `limitations` (2026-11-28).
- Revision 2026-11-28: "affected" means, for an authenticated report, the requirements whose definition one of its records uses, and for an unauthenticated report, every requirement. Previously every requirement in all cases; changed to match the specification's INSPIRE guide (decision for snapshot 2), which §11 allows. AC-10, EC-6 and EC-7 revised, IDs unchanged (2026-11-28).
- Admission collects all reasons from authorization, definition checks and constraints; non-decisive outcomes are distinct exclusion reasons; a comparison error never becomes `FAIL` (2026-11-28).
- `UNKNOWN` reasons are `NO_ADMISSIBLE_EVIDENCE` plus the distinct non-decisive reasons of admitted records; exclusion reasons stay in the trace (2026-11-28).
- `limitations` has two fixed lines (no discovery, no revocation channel) plus unsatisfiable constraints, duplicates and irrelevant reports, in a fixed order (2026-11-28).
- Traces, reasons and limitations are ordered deterministically, so any report order gives byte-identical JCS (2026-11-28).
