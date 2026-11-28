# PROJ-8: Trust Policy Matching and Constraint Combination

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3 (timestamps, durations, exact comparison).
- PROJ-4 (report model: issuer, assessment, coverage, records).
- PROJ-6 (key lookup interface, `UNKNOWN_KEY`): must be merged before this feature is built.
- PROJ-15 (`TrustPolicy`, `FitnessProfile` with evidence constraints).
- Followed by PROJ-9 (authentication uses the key lookup), PROJ-10 (admission uses definition authorization, effective constraints and the admission check).

## User Stories
- As a developer of the OVA I want to authenticate reports only with keys my authorized trust policy pins for the report's issuer, so that a key delivered by a report never becomes trusted.
- As a developer of the OVA I want to know for each record whether its issuer may assert its definition, and whether it meets the combined constraints of profile and policy, with every failed reason, so that the decision's trace explains each exclusion.
- As a profile author I want my evidence constraints to narrow, never widen, the evaluator's local policy, so that a profile cannot make weaker evidence acceptable.

## Out of Scope
- Whether the application has authorized the policy (request `trustPolicy` against the expected policy, `POLICY_UNAVAILABLE`): PROJ-9.
- Signature verification itself: PROJ-6.
- Credential validity (`NOT_YET_VALID`, `EXPIRED`), subject and scope matching, deduplication, `REPORT_ID_EQUIVOCATION`: PROJ-9.
- Matching records to requirements, definition checks, condition comparison, outcomes, traces, `limitations`: PROJ-7, PROJ-10.
- Extension semantics: sampled coverage (E1), retrievable evidence (E2), credential status (E4). Objects declaring them are already rejected (PROJ-4, PROJ-15).
- Independence of issuers under common control (§8.2: outside the baseline).

## Acceptance Criteria

### Key lookup from a trust policy (§8.2)
- [ ] AC-1: Given a valid `TrustPolicy`, when a key lookup is created from it, then it implements the PROJ-6 key lookup interface and returns, for (`issuer`, `kid`, `ES256`), the key of the trusted-issuer entry whose `issuer` equals `issuer` and whose key `id` equals `kid`, both as exact strings.
- [ ] AC-2: Given an `issuer` not in the policy, a `kid` that belongs to another issuer's entry, or an `alg` other than `ES256`, then the lookup returns no key.
- [ ] AC-3: Given two lookups over the same policy, then they return identical results; the lookup is immutable and thread-safe.

### Definition authorization (§8.2)
- [ ] AC-4: Given a policy, an authenticated report and one of its records, when definition authorization is checked, then it is granted exactly when the record's `definition` equals (same `id` and digest) an entry of `allowedDefinitions` of the trusted-issuer entry whose `issuer` equals the report's `issuer`; otherwise `UNAUTHORIZED_DEFINITION`.
- [ ] AC-5: Given a record whose definition is authorized for another issuer of the policy only, then `UNAUTHORIZED_DEFINITION`.

### Effective constraints per requirement (§5.3, §8.2)
- [ ] AC-6: Given a policy and a requirement, when the effective constraints are computed, then:
  - issuers = issuers of the policy's trusted-issuer entries ∩ the requirement's `allowedIssuers` (all policy issuers if absent);
  - methods = policy `allowedMethods` ∩ requirement `allowedMethods`, a missing side adding no restriction, both missing meaning "any method";
  - coverage = policy `allowedCoverage` (default `["complete"]`) ∩ requirement `allowedCoverage` (default `["complete"]`);
  - maximum age = the smaller of the two `maxAssessmentAgeSeconds`, the present one if only one is given, none if neither;
  - `evidenceAccess` = `retrievable` if either side says `retrievable`, otherwise `summary`.
- [ ] AC-7: Given an empty intersection of issuers, methods or coverage, then the effective constraints are marked "unsatisfiable" with every cause named (e.g. "allowedMethods of profile and policy have no common entry"); they are never widened.
- [ ] AC-8: Given the same policy and requirement, then the effective constraints are identical regardless of the order of entries in the arrays; the result lists its sets in a deterministic order.

### Admission check of a record (§5.3, §10.2, §10.3)
- [ ] AC-9: Given effective constraints, an authenticated report, one of its records and `evaluatedAt`, when admission is checked, then the result is "admitted" or the list of **all** failed reasons.
- [ ] AC-10: Given a report whose `issuer` is not in the effective issuers because the requirement's `allowedIssuers` excludes it, then `UNTRUSTED_ISSUER`, with a message stating that the profile excluded it.
- [ ] AC-11: Given an `assessment.method` not in the effective methods (exact `ArtifactRef` equality), then `METHOD_NOT_ALLOWED`; with "any method", no method check fails.
- [ ] AC-12: Given a report `coverage.kind` not in the effective coverage, then `COVERAGE_NOT_ALLOWED`.
- [ ] AC-13: Given a maximum age, when `evaluatedAt` − `assessment.endedAt` exceeds it, then `STALE_ASSESSMENT`; an age equal to the maximum is admitted; without a maximum age, no age check fails.
- [ ] AC-14: Given `assessment.endedAt` later than `evaluatedAt`, then `INVALID_TIME` (not `STALE_ASSESSMENT`).
- [ ] AC-15: Given a record with several failed checks (e.g. wrong method and stale), then all reasons are returned in the fixed order issuer, method, coverage, time.
- [ ] AC-16: Given two records of the same report with opposite results (one passes, one fails its requirement's condition), then their admission results are identical; the admission check does not look at values or outcomes.
- [ ] AC-17: Given unsatisfiable effective constraints, then each record is still checked and gets its individual reasons.

### Codes, determinism and quality
- [ ] AC-18: Given the reason codes of this feature (`UNTRUSTED_ISSUER`, `UNAUTHORIZED_DEFINITION`, `METHOD_NOT_ALLOWED`, `COVERAGE_NOT_ALLOWED`, `STALE_ASSESSMENT`, `INVALID_TIME`), then they are the specification's codes, used unchanged.
- [ ] AC-19: Given the same inputs, then all functions return identical results on Java 21 and 25 with any locale and time zone; ages are computed in whole seconds from the PROJ-3 timestamps.
- [ ] AC-20: Given the package(s) of this feature, then they use no network, no file system, no clock (`evaluatedAt` is always passed in) and no global mutable state.
- [ ] AC-21: Given each rule of §5.3 and §8.2 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.
- [ ] AC-22: Given Appendix A.1, A.2 (with a test key) and A.3 with `evaluatedAt` `2026-11-28T12:00:00Z`, then both records of A.2 are authorized and admitted for their requirements, with effective maximum ages of 31536000 s (height completeness) and 63072000 s (schema).

## Edge Cases
- EC-1: Policy without `allowedMethods`, requirement with `allowedMethods: [m1]` → effective methods `[m1]`.
- EC-2: Policy `allowedMethods: [m1]`, requirement `allowedMethods: [m2]` → unsatisfiable (methods); every record `METHOD_NOT_ALLOWED`.
- EC-3: Requirement `allowedIssuers` names an issuer not in the policy → that issuer is not effective (narrowing only); if no issuer remains → unsatisfiable (issuers).
- EC-4: Requirement `allowedCoverage: []` → unsatisfiable (coverage); every record `COVERAGE_NOT_ALLOWED`.
- EC-5: Policy maximum age 0 → only assessments that ended exactly at `evaluatedAt` are admitted.
- EC-6: Age of 31536001 s against a maximum of 31536000 s → `STALE_ASSESSMENT`.
- EC-7: Report issued today for an assessment that ended two years ago (§15.1 "old assessment reissued today") → age is measured from `endedAt`, so `STALE_ASSESSMENT` under a one-year maximum.
- EC-8: Two trusted-issuer entries cannot share an issuer (PROJ-15); the lookup never has to choose between entries.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`; pure functions over the PROJ-4/PROJ-15 models.
- `COVERAGE_NOT_ALLOWED` is listed under extension E1 in §11, but it is also the only fitting code for a core report whose `complete` coverage is not allowed; raised in [off-specification#18](https://github.com/open-fitness-framework/off-specification/issues/18). If the specification decides differently before this feature is built, the factory asks in its issue.

## Open Questions
- [ ] _none_

## Product Decisions
- PROJ-8 provides the trust policy semantics as pure functions: key lookup for PROJ-6, definition authorization, effective constraints, admission check. Authorizing the policy, validity, subject, deduplication and traces stay in PROJ-9/PROJ-10 (2026-11-28).
- Constraints only narrow: intersections, smaller maximum age, stricter `evidenceAccess`; an empty intersection is marked "unsatisfiable" with its cause, so evaluation can explain it in `limitations` (2026-11-28).
- The admission check reports every failed reason in a fixed order and never looks at values, so favourable and unfavourable evidence are treated alike (2026-11-28).
- A future `assessment.endedAt` is `INVALID_TIME`, not `STALE_ASSESSMENT`; an age equal to the maximum is admitted (2026-11-28).
- `COVERAGE_NOT_ALLOWED` is used in the core as well (2026-11-28).
