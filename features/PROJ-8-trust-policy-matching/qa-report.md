# QA Report: PROJ-8 Trust Policy Matching and Constraint Combination (#46)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · Java 21 (Java 25 runs in CI)

## Result
**Production-ready:** Yes
- Acceptance criteria: 22 of 22 passed
- Edge cases: 8 of 8 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0
- `./mvnw -B verify` green: 1032 tests in off-core (47 new); coverage of off-core 98.7 % lines / 94.2 % branches (gates 90 / 85); package `trust` 98 % lines, 94 % branches. spotless, Error Prone + NullAway, `-Werror` and javadoc pass.

## Acceptance criteria
- ✅ AC-1: `TrustPolicies.keyLookup(policy)` returns a `TrustPolicyKeyLookup` (implements `jose.KeyLookup`); the pinned key is returned for exact (issuer, `kid`, `ES256`) (`TrustPolicyKeyLookupTest.returnsPinnedKey`); trailing slash, upper case and trailing space do not match (`exactStrings`).
- ✅ AC-2: unknown issuer, another issuer's `kid` (both directions) and `ES384`, `RS256`, `none`, `es256`, `""` give no key (`noKey`).
- ✅ AC-3: two lookups over the same policy answer identically; 200 concurrent lookups on 8 threads return the same key (`identicalAndThreadSafe`). The lookup holds an immutable map only.
- ✅ AC-4: definitions in the issuer's `allowedDefinitions` are authorized; a missing definition, the same `id` with another digest, and an issuer without an entry give `UNAUTHORIZED_DEFINITION` (`DefinitionAuthorizationTest`).
- ✅ AC-5: a definition allowed only for another issuer of the policy → `UNAUTHORIZED_DEFINITION` (`otherIssuerOnly`).
- ✅ AC-6: issuers intersected (requirement issuer not in the policy is dropped); methods: both → intersection, one side → that side, none → "any method"; coverage defaults to `["complete"]` on both sides; smaller / present / no maximum age, including 0; `evidenceAccess` `summary` (`EffectiveConstraintsTest`). `retrievable` is E2 and cannot occur in valid inputs; the rule is implemented on the enum's strictness order.
- ✅ AC-7: empty intersections for issuers, methods and coverage (from the requirement and from the policy) mark the result unsatisfiable, every cause named in the order issuers, methods, coverage, with the spec's example message for methods; sets stay empty (`everyCause`, `methodsDisjoint`).
- ✅ AC-8: policies and requirements with permuted arrays give equal results with equal `toString`; issuers and methods are sorted (methods by `id`, then digest) (`orderIndependent`).
- ✅ AC-9: admitted → `TrustCheck.passed()`, otherwise a list of all reasons (`AdmissionTest.admitted`, `allReasonsInOrder`).
- ✅ AC-10: issuer excluded by `allowedIssuers` → `UNTRUSTED_ISSUER` with "excluded by the profile's allowedIssuers"; an issuer the policy does not trust → "not a trusted issuer of the policy".
- ✅ AC-11: method outside the effective methods (also same `id` with another digest) → `METHOD_NOT_ALLOWED`; with "any method" any method passes.
- ✅ AC-12: `allowedCoverage: []` → `COVERAGE_NOT_ALLOWED`.
- ✅ AC-13: age equal to the maximum admitted, one second more → `STALE_ASSESSMENT`; no maximum → no age failure even for 2001.
- ✅ AC-14: `endedAt` one second after `evaluatedAt` with maximum 0 → `INVALID_TIME` only.
- ✅ AC-15: issuer, method, coverage and time failures all returned in this order (with `STALE_ASSESSMENT` and with `INVALID_TIME`).
- ✅ AC-16: the passed test record and the measurement record of one report get equal results, admitted and not admitted. The check reads only issuer, method, coverage and `endedAt`.
- ✅ AC-17: unsatisfiable constraints (methods; coverage) still yield per-record reasons that differ by record (`unsatisfiableStillChecked`).
- ✅ AC-18: `TrustReasonCode.specName()` equals the six spec codes (`TrustQualityTest.specCodes`).
- ✅ AC-19: identical results under `tr-TR`, `ar-EG`, `th-TH-u-nu-thai`, `de-DE` and three time zones (`localeAndTimeZone`); ages are epoch-second differences; `evaluatedAt` with a fraction is rejected (`IllegalArgumentException`). Java 25 is covered by CI.
- ✅ AC-20: source scan of the package: no `java.net`, `java.nio.file`, `java.io`, `Instant.now`, `Clock`, `Locale`, `String.format` or non-final statics (`noNetworkFilesClockOrGlobalState`).
- ✅ AC-21: every test display name starts with its spec section (§5.3, §8.2, §8.1, §10.2/§10.3, §4.2, §11, §15.1); coverage gates hold.
- ✅ AC-22: A.3 (with TEST ONLY key 1 pinned under the A.3 key id) verifies the signed A.2 through the policy lookup; both records authorized and admitted at `2026-11-28T12:00:00Z`; effective maximum ages 63072000 s (schema) and 31536000 s (height completeness) (`AppendixATest`).

## Edge cases
- ✅ EC-1: policy without methods, requirement `[m1]` → `[m1]`.
- ✅ EC-2: `[m1]` vs `[m2]` → unsatisfiable (methods); the record gets `METHOD_NOT_ALLOWED`.
- ✅ EC-3: requirement issuer not in the policy is not effective; none left → unsatisfiable (issuers).
- ✅ EC-4: requirement `allowedCoverage: []` → unsatisfiable (coverage); record `COVERAGE_NOT_ALLOWED`.
- ✅ EC-5: maximum 0 admits only `endedAt` = `evaluatedAt`.
- ✅ EC-6: 31536001 s vs 31536000 s → `STALE_ASSESSMENT`.
- ✅ EC-7: report issued 2026-11-02 for an assessment that ended 2024-11-28 → `STALE_ASSESSMENT` under one year.
- ✅ EC-8: several keys of one issuer are each found by their own `kid`; PROJ-15 rejects duplicate issuers, so the lookup never chooses.

## Security
- A key carried in a report is never used: the lookup only answers from the policy, matched on exact strings; a `kid` of another issuer cannot authenticate a report (AC-2).
- Profiles only narrow: no path widens issuers, methods, coverage or maximum age; empty intersections stay empty.
- No I/O, no clock, no global state; all result types are immutable.

## Observations
- `retrievable` (E2) cannot be constructed in the core, so the "retrievable wins" branch is unreachable today; it is implemented for when E2 is supported.
- `COVERAGE_NOT_ALLOWED` is used in the core as decided in the spec (off-specification#18 still open), noted in `TrustReasonCode`.
