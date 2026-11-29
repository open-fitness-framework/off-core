# Design: PROJ-10 Evaluation B – Matching, Admission, Outcomes, Decision

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core.eval                       (exported, extends PROJ-9) §10.3–§10.5, §11
    +-- Evaluator                      façade: configured once (resolver, authorized policies,
    |                                  supported definitions, limits, identity);
    |                                  evaluate(requestRef, decisionId, decidedAt) → FitnessDecision
    +-- (package-private)
        +-- DecisionSteps              steps 6–8 over a PreparedEvaluation: per requirement
        |                              matching, admission, comparison, outcome; aggregation
        +-- Traces                     builds and sorts trace entries (deterministic order)
        +-- Limitations                the fixed limitation lines in the fixed order
```
Existing PROJ-9 types are reused unchanged. The façade's name equals the model type
`model.Evaluator` (the evaluator identity in a decision); the package tells them apart, the façade
refers to the identity type with its full name.

## B) Data model
Only immutable values in memory, nothing is stored:
- **Configuration** (`Evaluator`): resolver, the set of authorized policy `ArtifactRef`s (non-empty),
  `SupportedDefinitions`, `EvaluationLimits`, the evaluator identity (`model.Evaluator`: absolute
  URI `id`, non-empty `version`). All fields final and immutable; thread-safe if the resolver is.
- **Per evaluation** (local only): the request ref, decision id and `decidedAt` from the caller,
  the PROJ-9 `PreparationResult`, and per requirement the accepted and excluded trace entries,
  the set of non-decisive reasons seen and the effective constraints (PROJ-8).
- **Output:** a `FitnessDecision` (PROJ-15), `specVersion` `0.3-draft`; its JCS bytes come from
  `Jcs.write` (PROJ-5).

## C) Technical decisions
- **Reading the request (AC-3, AC-4).** The request is resolved through `VerifiedResolution` with the
  per-artifact limit: not found or digest mismatch → error decision with `INVALID_REQUEST`, limit →
  `RESOURCE_LIMIT`. Then PROJ-9 `EvaluationPreparation.prepare` runs; every PROJ-9 evaluation error
  is copied unchanged (AC-6). If the request bytes are a valid request and `evaluatedAt` is later
  than `decidedAt`, `evaluate` throws `IllegalArgumentException` before anything else is resolved
  (caller error). `decidedAt` with fractional seconds and a `decisionId` that is not an absolute
  URI are caller errors as well (`IllegalArgumentException`).
- **Matching (AC-7, AC-8, EC-5).** For each requirement in profile order and each applicable
  report: a record matches when its `definition` equals the statement's (same `id` and digest) and
  `Jcs.parametersEqual`. Same `definition`, other `parameters` → `PARAMETERS_MISMATCH`, unless the
  record exactly matches another requirement of the profile. Other definitions are ignored.
- **Unsupported definition (AC-9).** Requirements listed in `CheckedProfile.unsupported()`:
  matching records → `UNSUPPORTED_DEFINITION` in `excludedTrace`, outcome `UNKNOWN` with
  `["UNSUPPORTED_DEFINITION"]`; `PARAMETERS_MISMATCH` and pre-matching exclusions are still listed
  (they are matching facts, not admission).
- **Reports excluded before matching (AC-10, EC-6, EC-7).** `Excluded` and `Quarantined` inventory
  entries: authenticated → listed at every requirement whose definition is used by at least one of
  the report's records, `report` = payload `id`; not authenticated → listed at every requirement,
  `report` = `ArtifactRef` `id`. No `assertion`, reasons = PROJ-9 reasons in their order.
- **Admission (AC-13, AC-14, EC-8).** For a matched record of a supported requirement, in this
  order: `TrustPolicies.authorizeDefinition`, `SupportedDefinitions.checkRecord` (each problem
  mapped with `DefinitionReasonCodes.forRecord`; a problem without a spec code becomes
  `INVALID_VALUE`), `TrustPolicies.checkAdmission` with the requirement's effective constraints and
  `evaluatedAt`. All reasons are collected; repeated codes are kept once (first position), so a
  record with two schema problems shows `INVALID_VALUE` once.
- **Decisive values (AC-15 – AC-18).** Admitted test: `earl:passed` → `true`, `earl:failed` →
  `false`; completed measurement → its `value`. Non-decisive mapping exactly as AC-16. The value is
  compared with `TypedValues.compare` (exact arithmetic); a comparison violation becomes an
  exclusion with `UNIT_MISMATCH` or `INVALID_VALUE` (never `FAIL`). Each requirement evaluates its
  records independently (AC-19).
- **Outcomes and aggregation (AC-20 – AC-23).** Exactly per §10.4/§10.5 and AC-21; `UNKNOWN`
  reasons = `NO_ADMISSIBLE_EVIDENCE` then the distinct non-decisive reasons of admitted records in
  the order `EXECUTION_ERROR`, `INCONCLUSIVE`, `INAPPLICABLE`, `NOT_EXECUTED`.
- **Limitations (AC-11, AC-12, AC-24).** The two fixed lines; then per requirement with
  unsatisfiable effective constraints, in profile order, "Requirement <id>: <causes>; no evidence
  can be admitted." where several causes are joined with "; " (accepted assumption from the
  check); then one duplicate line per `Duplicate` entry, sorted by plain `String` order; then the
  line for applicable reports without any record whose definition is used by a requirement, if
  there is at least one. Error decisions have only the two fixed lines.
- **Determinism (AC-25 – AC-27).** Trace entries are sorted by `report`, then `assertion` (absent
  first), then the reasons/predicate as a final tie-breaker, so equal-looking entries from report
  variants never depend on input order. PROJ-9 already makes the inventory states order-independent;
  limitations are sorted or counted. No clock, no locale-dependent formatting, no static mutable
  state.
- **Never throws for inputs (AC-2).** Every decision is built through the PROJ-15 record
  constructors. One gap: a trace `report` must be an HTTPS URI without fragment (PROJ-15), while a
  `reportResources` `id` may be any absolute URI. An unauthenticated report whose `ArtifactRef` `id`
  is not usable as a trace `report` cannot be listed; it is accounted for by one extra limitation
  line ("Report <id> was excluded before matching (<reasons>) and cannot be named in a trace.")
  after the AC-24 lines. This case lies outside the acceptance criteria and is flagged in the PR.
- **Tests (AC-28 – AC-30).** Test classes per area (façade, matching, admission, outcomes,
  limitations/determinism), Appendix A.5 end to end with the A.6 definitions supported, one test per
  §15.1 core case; display names start with the spec section.

## D) Dependencies
None. Uses PROJ-3 (`TypedValues.compare`), PROJ-5 (`Jcs`, `VerifiedResolution`), PROJ-7
(`SupportedDefinitions`, `DefinitionReasonCodes`), PROJ-8 (`TrustPolicies`), PROJ-9
(`EvaluationPreparation`, inventory) and the PROJ-15 decision model.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **Façade in `eval`, named `Evaluator`** | **Alternative:** `DecisionEvaluator` to avoid the name
  clash with `model.Evaluator` | **Trade-off:** matches the spec wording; the clash is resolved by
  the package (2026-11-29)
- **Caller errors throw, input errors never** | **Alternative:** error decision for a `decidedAt`
  before `evaluatedAt` | **Trade-off:** fixed by the spec's product decision (2026-11-29)
- **Distinct reason codes within one trace entry** | **Alternative:** one code per problem |
  **Trade-off:** reason codes are categories; the fine problems are visible through PROJ-7 directly
  (2026-11-29)
- **Extra limitation line for an unnameable report** | **Alternative:** throw, or drop silently |
  **Trade-off:** keeps AC-2 (never throws) and §11 (every report accounted for) in a corner case
  the spec does not cover (2026-11-29)

## Implementation notes
- Built as planned in the exported package `org.openfitnessframework.off.core.eval`: `Evaluator` (public façade, `create` + `evaluate`) and the package-private `DecisionSteps` (steps 6–8, trace order, limitations). Traces and limitations did not need their own classes; the comparators `EXCLUDED_ORDER` / `ACCEPTED_ORDER` live in `DecisionSteps`.
- The fixed limitation lines are public constants `Evaluator.SUBMITTED_ONLY` and `Evaluator.NO_REVOCATION`.
- Matching keys every statement once (definition + JCS text of the parameters) instead of comparing pairs; found in QA, keeps matching linear in records × requirements.
- The comparison is a package-private `DecisionSteps.compare`, so the defensive AC-18 path is tested directly (PROJ-7 prevents it end to end).
- Request reading: a valid request is read once to check `decidedAt` against `evaluatedAt`, then passed to `EvaluationPreparation.prepare` as a model; invalid bytes go to the bytes overload so PROJ-9 produces its errors.
- Tests: `EvaluatorTest`, `DecisionAppendixATest`, `MatchingTest`, `RecordAdmissionTest`, `OutcomeTest`, `DeterminismTest`, `DecisionSection15Test`; fixtures in `DecisionFixtures` (A.6 definitions as own fixtures, re-pinned into A.1, A.2 and A.3).
