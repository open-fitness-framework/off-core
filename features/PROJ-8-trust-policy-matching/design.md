# Design: PROJ-8 Trust Policy Matching and Constraint Combination

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core.trust                    (new, exported) §5.3, §8.2 trust policy semantics as pure functions
    +-- TrustPolicies                façade with four entry points:
    |                                keyLookup(policy), authorizeDefinition(policy, credential, record),
    |                                effectiveConstraints(policy, requirement),
    |                                checkAdmission(constraints, credential, record, evaluatedAt)
    +-- TrustPolicyKeyLookup         the PROJ-6 KeyLookup over the keys pinned in a TrustPolicy
    +-- EffectiveConstraints         result of combining profile and policy for one requirement
    +-- UnsatisfiableCause           one named cause of unsatisfiable constraints (member + message)
    +-- TrustCheck                   result of authorization or admission: passed, or all reasons
    +-- TrustReason                  one failed reason: spec reason code + English message
    +-- TrustReasonCode              UNTRUSTED_ISSUER, UNAUTHORIZED_DEFINITION, METHOD_NOT_ALLOWED,
                                     COVERAGE_NOT_ALLOWED, STALE_ASSESSMENT, INVALID_TIME
```
No existing type changes. The `jose.KeyLookup` Javadoc already announces the policy lookup.

## B) Data model
Only immutable values in memory, nothing is stored:
- **Key lookup:** a map from the exact pair (issuer, key `id`) to the P-256 public key, built once from the policy's trusted-issuer entries. Only `ES256` is answered.
- **Effective constraints:** the effective issuers (sorted), the effective methods (sorted; or "any method"), the effective coverage kinds (sorted), the effective maximum age in seconds (or none), the effective `evidenceAccess`, the list of unsatisfiable causes (empty when satisfiable) and, internally, the policy's issuers (to tell "excluded by the profile" from "not trusted by the policy" in messages). Sorting is plain string order: issuers by string, methods by `id`, then digest algorithm, then digest value, coverage by its spec name.
- **Trust check:** a list of reasons; empty means authorized / admitted. Each reason is a `TrustReasonCode` (whose `specName()` is exactly the specification's code) and an English message for traces.

## C) Technical decisions
- **Key lookup (AC-1 – AC-3, EC-8).** Built from a valid `TrustPolicy`; every pinned key is converted with the PROJ-6 `P256PublicKey` conversion at construction. `find(issuer, kid, alg)` returns the key only for an exact (issuer, `id`) match and `alg` `ES256`; a `kid` of another issuer's entry does not match because the pair is the key. Immutable map, so lookups are thread-safe and two lookups over the same policy answer identically.
- **Definition authorization (AC-4, AC-5).** Finds the trusted-issuer entry whose `issuer` equals the credential's `issuer` exactly and checks whether the record's `definition` equals one of its `allowedDefinitions` (`ArtifactRef` equality: same `id` and same digest). Entries of other issuers are never consulted. Otherwise one `UNAUTHORIZED_DEFINITION` reason naming the definition and the issuer.
- **"Authenticated report".** The functions take the `FitnessReportCredential` (PROJ-9 passes `VerifiedReport.credential()`); authentication is PROJ-6/PROJ-9's job. Passing a record that is not one of the credential's records is a programming error (`IllegalArgumentException`).
- **Effective constraints (AC-6 – AC-8).** Pure set operations over the policy and the requirement's `evidence` (absent `evidence` = no profile restriction):
  - issuers: the policy's trusted issuers, intersected with the profile's `allowedIssuers` when present (narrowing only, EC-3);
  - methods: both present → intersection; one present → that one; none → "any method" (EC-1);
  - coverage: each side defaults to `["complete"]`, then intersection (EC-4);
  - maximum age: the smaller present value, or none;
  - `evidenceAccess`: the stricter level present on either side, `summary` when neither says anything. The core knows only `summary` (`retrievable` is E2 and rejected by PROJ-15), so in practice the result is always `summary`; the rule is implemented on the enum's strictness order so it holds once E2 arrives.
  - Every empty intersection adds an `UnsatisfiableCause` in the fixed order `allowedIssuers`, `allowedMethods`, `allowedCoverage`, with a message such as "allowedMethods of profile and policy have no common entry". Nothing is widened; the empty set stays empty.
  - Inputs are deduplicated and sorted, so array order never changes the result.
- **Admission check (AC-9 – AC-17).** Looks only at report-level fields: `issuer`, `assessment.method`, `coverage.kind`, `assessment.endedAt`, and `evaluatedAt`. Checks always run all four, in this order, and collect every failure:
  1. issuer not in effective issuers → `UNTRUSTED_ISSUER`; the message says "excluded by the profile's allowedIssuers" when the policy trusts the issuer, otherwise "not a trusted issuer of the policy";
  2. method not in effective methods (exact `ArtifactRef`) → `METHOD_NOT_ALLOWED`; skipped for "any method";
  3. coverage kind not in effective coverage → `COVERAGE_NOT_ALLOWED`;
  4. `endedAt` later than `evaluatedAt` → `INVALID_TIME`; otherwise, with a maximum age, age = `evaluatedAt` − `endedAt` in whole seconds; greater than the maximum → `STALE_ASSESSMENT` (equal is admitted, EC-5, EC-6). Age is measured from `endedAt`, never from `issuedAt` (EC-7).
  Values, outcomes and the record's content are never read, so favourable and unfavourable records of a report get identical results (AC-16). Unsatisfiable constraints are no shortcut: each record gets its own reasons (AC-17).
- **Whole seconds (AC-19).** PROJ-3 timestamps have no fractions. `evaluatedAt` must have zero nanoseconds as well (`IllegalArgumentException` otherwise), so ages are exact integer seconds via epoch seconds; no `Duration` rounding, no time zone, no locale.
- **Codes (AC-18).** `TrustReasonCode.specName()` returns the six specification codes unchanged. `COVERAGE_NOT_ALLOWED` is used in the core as decided in the spec (off-specification#18), noted in a code comment.
- **Purity (AC-20).** No clock, file system, network or static mutable state in the package; `evaluatedAt` is a parameter. Messages are built with plain string concatenation (no locale-sensitive formatting).
- **Tests (AC-21, AC-22).** One test class per entry point plus a quality test (no `Instant.now`, no `java.io.File`/`java.net`/`java.nio.file` in the package sources) and an Appendix A test: A.3 with the PROJ-6 test key 1 pinned as its key, A.2 signed with it and verified through the policy lookup, then both records authorized and admitted at `2026-11-28T12:00:00Z` with effective maximum ages 31536000 s (height completeness) and 63072000 s (schema). Display names start with the spec section (`§8.2`, `§5.3`).

## D) Dependencies
None. Uses only the PROJ-4/PROJ-15 models and PROJ-6 `KeyLookup` / `P256PublicKey`.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **One façade `TrustPolicies` with static functions** | **Alternative:** methods on `TrustPolicy` | **Trade-off:** keeps the model package free of evaluation semantics and the `trust` package self-contained; callers have one entry point (2026-11-28)
- **Own `TrustReasonCode` enum instead of new `ViolationCode`s** | **Alternative:** add six `ViolationCode`s with pointers | **Trade-off:** these are not validation violations of a document (no pointer), they are the spec's exclusion reasons; an enum with `specName()` maps 1:1 to the spec codes (2026-11-28)
- **Credential instead of `VerifiedReport` as input** | **Alternative:** require `VerifiedReport` | **Trade-off:** `VerifiedReport` can only be created by verification, which would make the functions hard to use and test in isolation; PROJ-9 only calls them after authentication (2026-11-28)
- **`evaluatedAt` must be whole seconds** | **Alternative:** truncate fractions | **Trade-off:** truncation could hide an `endedAt` in the future by under a second; rejecting fractions keeps ages exact and matches the §4.2 timestamp format (2026-11-28)

## Implementation notes
- Built as planned: `TrustPolicies` (façade), `TrustPolicyKeyLookup`, `EffectiveConstraints`, `UnsatisfiableCause`, `TrustCheck`, `TrustReason`, `TrustReasonCode` in the new exported package `org.openfitnessframework.off.core.trust`.
- `EffectiveConstraints` is a final class rather than a record so that the policy's issuer list (only needed for the `UNTRUSTED_ISSUER` message "excluded by the profile") stays package-private.
- Methods with the same `id` are ordered by digest algorithm, then digest value; all orderings use plain `String` comparison.
- `KeyAlgorithm` only has `ES256`, so every pinned key enters the lookup; the `alg` check happens on each `find`.
- Tests: `TrustPolicyKeyLookupTest`, `DefinitionAuthorizationTest`, `EffectiveConstraintsTest`, `AdmissionTest`, `AppendixATest` (A.3 with TEST ONLY key 1 pinned under the A.3 key id, A.2 signed and verified through the policy lookup), `TrustQualityTest`.
