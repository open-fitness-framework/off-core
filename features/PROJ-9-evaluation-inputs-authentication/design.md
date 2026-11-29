# Design: PROJ-9 Evaluation A – Inputs, Authentication, Subject, Time, Deduplication

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core.eval                       (new, exported) §10.1, §10.2 steps 1–5
    +-- EvaluationPreparation          façade: prepare(request bytes | request model, resolver,
    |                                  authorized policies, supported definitions, limits)
    +-- EvaluationLimits               all limits of one evaluation, immutable, with defaults
    +-- PreparationResult              sealed: EvaluationError | PreparedEvaluation
    +-- EvaluationError                non-empty list of DecisionError (spec code + message)
    +-- PreparedEvaluation             validated request, checked profile, policy, key lookup,
    |                                  report inventory
    +-- InventoryEntry                 sealed, one per reportResources entry:
    |     Applicable | Excluded | Duplicate | Quarantined
    +-- ReportReason                   one reason of an excluded/quarantined report: code + message
    +-- ReportReasonCode               the spec codes of steps 2–5 (plus interim REPORT_UNAVAILABLE)
    +-- internal (not exported)
        +-- InputStep                  step 1: request, policy, profile, cross-checks
        +-- ReportSteps                steps 2–4 per distinct ArtifactRef
        +-- Deduplication              step 5 over the authenticated reports
```
No existing type changes. The PROJ-10 `Evaluator` façade will call `EvaluationPreparation.prepare`.

## B) Data model
Only immutable values in memory, nothing is stored:
- **Limits:** the PROJ-3 `JsonLimits` for every document read (request, profile, policy, JWS), the
  per-artifact byte limit (16 MiB), the maximum number of `reportResources` (10,000) and the maximum
  total of verified bytes over all resolved artifacts (256 MiB). One constant `DEFAULTS`.
- **Evaluation error:** a list of `DecisionError` (the §11 `errors` entry, exactly `code` and
  `message`), so PROJ-10 copies it unchanged into the decision.
- **Prepared evaluation:** the request model, the `CheckedProfile` of PROJ-7 (profile plus the
  requirements with unsupported definitions, which PROJ-10 needs), the policy, the PROJ-8 key lookup
  of the policy, and the inventory.
- **Inventory entry:** the `ArtifactRef` from the request plus exactly one state:
  - *applicable*: the PROJ-6 `VerifiedReport` (credential, original payload bytes, key, `kid`);
  - *excluded*: the reasons; plus the `VerifiedReport` when the report was authenticated (excluded in
    step 3 or 4), so PROJ-10 can find the affected requirements; absent when step 2 failed;
  - *duplicate*: the `ArtifactRef` of the primary;
  - *quarantined*: the reasons (step 3/4 reasons, then `REPORT_ID_EQUIVOCATION`) and the
    `VerifiedReport`.
- **Report reason:** a `ReportReasonCode` whose `specName()` is the spec code, and an English message.

## C) Technical decisions
- **Never throws for inputs (AC-1).** Bad bytes, missing artifacts and invalid documents always end
  in a result. Only programming errors (null arguments, empty authorized set) throw, and an
  `OffException` from resolver I/O propagates, as documented for the resolvers.
- **Step 1 (AC-3 – AC-11).** Order: request, policy, profile, cross-checks; all errors collected.
  - Request bytes are read with the document limits. Every violation becomes one error: reader
    `RESOURCE_LIMIT` → `RESOURCE_LIMIT`, `UNSUPPORTED_EXTENSION` → `UNSUPPORTED_EXTENSION`, all
    others → `INVALID_REQUEST`. An invalid request ends step 1 (nothing to resolve).
  - More `reportResources` than allowed → only `RESOURCE_LIMIT`, nothing is resolved.
  - Policy: the request's `trustPolicy` must equal one authorized `ArtifactRef` exactly (`id` and
    digest), otherwise `POLICY_UNAVAILABLE` without resolving. Not found, digest mismatch, artifact
    limit, reader limits and every invalid-policy violation → `POLICY_UNAVAILABLE`; declared
    extensions → `UNSUPPORTED_EXTENSION`.
  - Profile: not found / digest mismatch / invalid → `INVALID_PROFILE`; artifact limit or reader
    limit → `RESOURCE_LIMIT`; declared extensions → `UNSUPPORTED_EXTENSION`; a valid profile is
    checked with PROJ-7 `checkRequirements`, every violation → `INVALID_PROFILE`.
  - Policy and profile are checked independently. Cross-checks only when both are valid: `purpose`
    against the profile's `purpose.id`, and the request's `requiredExtensions` (absent = empty)
    against the union of the profile's and the policy's, compared as sets → `INVALID_REQUEST`.
  - The `id` inside the profile or policy is never compared with the `ArtifactRef` `id` (AC-9).
  - Message format: `<document>: <fine code> at <pointer>: <message>`, e.g.
    `profile https://…: SCHEMA_VIOLATION at /requirements/1/statement/parameters: …`.
- **Step 2 (AC-12 – AC-15).** Each distinct `ArtifactRef` is resolved once, with the per-artifact
  limit: not found → `REPORT_UNAVAILABLE` (interim code, off-specification#19, noted in a code
  comment), digest mismatch → `DIGEST_MISMATCH`, limit → `RESOURCE_LIMIT`. Verified bytes go to the
  PROJ-6 verifier with the PROJ-8 key lookup and the document limits. Exactly one reason is chosen
  from its violations, in the order of §10.2:
  1. JWS form, header, algorithm, key, signature and size codes (at most one exists) → their PROJ-6
     mapping (`INVALID_SIGNATURE`, `UNTRUSTED_ISSUER`, `RESOURCE_LIMIT`);
  2. otherwise the first credential-structure violation other than `UNSUPPORTED_EXTENSION` → its
     `ViolationCode` mapping (`INVALID_VALUE`, `INVALID_TIME`, `RESOURCE_LIMIT`; codes without a
     fixed mapping such as `JSON_SYNTAX` in the payload → `INVALID_VALUE`);
  3. otherwise `UNSUPPORTED_EXTENSION` (a declared extension; also covers `credentialStatus` with
     E4 declared; `credentialStatus` without E4 is a structure violation, `INVALID_VALUE`).
  A report failing step 2 is never inspected further and takes no part in step 5.
- **Steps 3 and 4 (AC-16 – AC-20).** For authenticated reports, all reasons in this order:
  `SUBJECT_MISMATCH` (asset binding not equal in all five attributes; the message names the differing
  ones), `SCOPE_MISMATCH`, `NOT_YET_VALID` (`evaluatedAt` < `validFrom`) or `EXPIRED`
  (`evaluatedAt` ≥ `validUntil`), and one `INVALID_TIME` whose message lists every broken order of
  `startedAt` ≤ `endedAt` ≤ `issuedAt` ≤ `evaluatedAt` (`startedAt` only when present). Freshness
  is not checked (PROJ-10).
- **Step 5 (AC-21 – AC-25).** Authenticated reports (also those excluded in steps 3/4) are grouped
  by exact `issuer` and `id`. The payloads are compared by JCS bytes of the parsed original payload.
  - One distinct payload in a group: the primary is the `ArtifactRef` that sorts first by digest
    value, then `id` (plain `String` order); the others become *duplicate of* the primary; the
    primary keeps its own state (applicable or excluded).
  - Several distinct payloads: every member, including JCS-equal ones, is *quarantined* with its
    step 3/4 reasons followed by `REPORT_ID_EQUIVOCATION`.
  - The same `ArtifactRef` listed several times: the first occurrence carries the state, every later
    occurrence is *duplicate of* that state's primary (the ref itself or its group's primary), or
    *quarantined* with the same reasons when the ref is quarantined.
  - `corrects` is never read. Different issuers never form a group.
- **Total byte limit and order independence (AC-27, AC-28).** Verified bytes of profile, policy and
  every distinct report are summed; once the sum exceeds the limit the result is only the evaluation
  error `RESOURCE_LIMIT`. The sum over distinct refs does not depend on order, and the primary rule
  uses only the refs, so any permutation gives the same states; only listing order follows the
  request.
- **Purity (AC-29).** No clock (`evaluatedAt` comes from the request), no static mutable state, no
  file or network access except through the resolver passed in; messages use plain concatenation.
- **Tests (AC-30 – AC-33).** One test class per step plus inventory/determinism, Appendix A end to
  end (A.3 with TEST ONLY key 1, A.2 signed with it, A.1, A.4 re-pinned to the actual bytes in an
  in-memory resolver), the §15.1 cases, and a quality test (no `Instant.now`, no `java.io.File`,
  `java.net`, `java.nio.file` in the package). Display names start with the spec section.

## D) Dependencies
None. Uses PROJ-3 (`JsonLimits`, `OffJson`), PROJ-5 (`VerifiedResolution`, `Jcs`), PROJ-6
(`ReportVerifier`, `VerifiedReport`), PROJ-7 (`SupportedDefinitions`), PROJ-8
(`TrustPolicies.keyLookup`) and the PROJ-15 models.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **Errors as `DecisionError`** | **Alternative:** own error type with fine code and pointer |
  **Trade-off:** PROJ-10 copies errors into the decision unchanged; the fine code and pointer stay
  readable in the message (AC-10) (2026-11-29)
- **One error per violation** | **Alternative:** one error per document | **Trade-off:** every
  problem is visible with its pointer; a broken document can produce several errors (2026-11-29)
- **Resolve each distinct `ArtifactRef` once** | **Alternative:** resolve every entry |
  **Trade-off:** identical entries are identical bytes; resolving once keeps the total byte count
  order-independent and avoids double work (2026-11-29)
- **Excluded entries keep the `VerifiedReport` when authenticated** | **Alternative:** reasons only |
  **Trade-off:** PROJ-10 needs the records' definitions to list the report under the affected
  requirements (PROJ-10 AC-10) (2026-11-29)
- **One `INVALID_TIME` reason for several broken orders** | **Alternative:** one reason per order |
  **Trade-off:** reasons stay a set of codes in the fixed order of AC-20; the message names every
  broken order (2026-11-29)
- **Structure before declared extensions in step 2** | **Alternative:** extension first |
  **Trade-off:** follows the order of §10.2 ("credential structure … Check declared extension
  support"); a report that only declares an extension gets `UNSUPPORTED_EXTENSION` (2026-11-29)

## Implementation notes
- Built as planned in the new exported package `org.openfitnessframework.off.core.eval`: `EvaluationPreparation` (façade, two `prepare` overloads for bytes and model), `EvaluationLimits`, `PreparationResult`, `EvaluationError`, `PreparedEvaluation`, `InventoryEntry` (`Applicable`, `Excluded`, `Duplicate`, `Quarantined`), `ReportReason`, `ReportReasonCode`.
- Deviation: the implementation classes `InputStep`, `ReportSteps` (steps 2–5 incl. deduplication) and `ByteBudget` are package-private in `eval` instead of an `.internal` package; they need no access from other packages and stay invisible outside the module either way.
- Deviation: `PreparedEvaluation` does not hold the key lookup. `TrustPolicyKeyLookup` has identity equality, which would make two equal preparations unequal (AC-29); PROJ-10 rebuilds it with `TrustPolicies.keyLookup(policy())`.
- The extension-union cross-check is a static helper (`InputStep.extensionsConsistent`) and tested directly: with off-core's validation, request, profile and policy can never declare extensions, so the check cannot fail through the public API today. The same holds for `SCOPE_MISMATCH`: the core knows only the `whole` scope, so the comparison is in place but cannot differ.
- Tests: `InputStepTest`, `ReportAuthenticationTest`, `SubjectTimeTest`, `DeduplicationTest`, `InventoryTest` (states, permutations, total limit, locale/time zone, source and code checks), `Section15Test`, `AppendixATest`, `EvaluationLimitsTest`, `ResultTypesTest`; fixtures in `EvalFixtures` (A.3 with TEST ONLY key 1 under the A.3 key id, reports signed with it).
