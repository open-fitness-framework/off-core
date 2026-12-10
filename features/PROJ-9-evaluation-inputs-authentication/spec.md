# PROJ-9: Evaluation A – Inputs, Authentication, Subject, Time, Deduplication

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-5 (verified resolution, JCS equality), PROJ-6 (JWS verification), PROJ-7 (supported definitions, requirement checks), PROJ-8 (key lookup from the policy), PROJ-15 (request, profile, policy models): all must be merged before this feature is built.
- Followed by PROJ-10 (matching, admission, outcomes, aggregation, the `FitnessDecision` and the `Evaluator` façade), which consumes the prepared evaluation of this feature.

## User Stories
- As a developer of the OVA I want invalid, unresolvable or unauthorized inputs to end the evaluation with a precise evaluation error, so that a decision is never computed on a profile or policy that should not be used.
- As a developer of the OVA I want every submitted report to be accounted for – authenticated and applicable, excluded with all reasons, duplicate, or quarantined – so that the decision can explain what happened to each input.
- As an auditor I want identical reports to count once and conflicting reports with the same identity to be quarantined, independent of the order in which reports were submitted.
- As an operator of a component I want resource limits passed in explicitly, so that an evaluation stops with an error instead of producing a partial result.

## Out of Scope
- Matching records to requirements, `PARAMETERS_MISMATCH`, admission under constraints (including freshness), definition checks of records, outcomes, aggregation, traces, `limitations`, building the `FitnessDecision`, the `Evaluator` façade: PROJ-10.
- Network access, discovery of reports, retries, timeouts (the caller's concern).
- Extensions (E1–E5); declared extensions are rejected as specified below.
- Reading limits from files, environment variables or system properties.

## Acceptance Criteria

### Inputs and result
- [ ] AC-1: Given an evaluation request (bytes or model), a resolver, a non-empty set of authorized trust policy `ArtifactRef`s, a set of supported definitions (PROJ-7) and an `EvaluationLimits` object, when the evaluation is prepared, then the result is either an **evaluation error** (non-empty list of errors, each with a specification reason code and an English message) or a **prepared evaluation** (validated request, profile and policy, and the report inventory); no exception is thrown for any input.
- [ ] AC-2: Given `EvaluationLimits`, then it bundles the PROJ-3 document limits, the per-artifact limit (default 16 MiB), the maximum number of `reportResources` (default 10,000) and the maximum total resolved bytes (default 256 MiB); defaults are documented and immutable; limits come only from this object, never from files, environment variables or system properties.

### Step 1: validate and resolve inputs (§10.1)
- [ ] AC-3: Given request bytes larger than the document limit, or more `reportResources` than allowed, then the result is the evaluation error `RESOURCE_LIMIT`, and nothing is resolved.
- [ ] AC-4: Given an invalid request (PROJ-15), then `INVALID_REQUEST`; given a request that declares extensions, then `UNSUPPORTED_EXTENSION`; in both cases profile and policy are not resolved.
- [ ] AC-5: Given a request whose `trustPolicy` is not one of the authorized `ArtifactRef`s (exact `id` and digest), then `POLICY_UNAVAILABLE`, and the policy is not resolved.
- [ ] AC-6: Given an authorized policy that is not found, has a `DIGEST_MISMATCH`, exceeds the artifact limit or is invalid (PROJ-15), then `POLICY_UNAVAILABLE`; one that declares extensions, then `UNSUPPORTED_EXTENSION`.
- [ ] AC-7: Given a profile that is not found or has a `DIGEST_MISMATCH`, or is invalid (PROJ-15), or has a requirement that contradicts a supported definition (PROJ-7), then `INVALID_PROFILE`; one that exceeds the artifact limit, then `RESOURCE_LIMIT`; one that declares extensions, then `UNSUPPORTED_EXTENSION`.
- [ ] AC-8: Given a valid request, policy and profile, when the request `purpose` differs from the profile's `purpose.id`, or the request `requiredExtensions` differ from the union of the profile's and the policy's, then `INVALID_REQUEST`.
- [ ] AC-9: Given a profile or policy whose own `id` differs from the `id` of the `ArtifactRef` that pinned it, then no error is reported (the digest binds the content).
- [ ] AC-10: Given several input errors, then all of them are returned (policy and profile checked independently; cross-checks only when both are valid), each message naming the fine-grained off-core code and the pointer, ordered request, policy, profile, cross-checks.
- [ ] AC-11: Given an empty `reportResources`, then the result is a prepared evaluation with an empty inventory, not an error.

### Step 2: resolve and authenticate reports (§10.2, §8.1, §8.2)
- [ ] AC-12: Given a `reportResources` entry, when it is resolved, then not found → excluded `REPORT_UNAVAILABLE`, `DIGEST_MISMATCH` → excluded `DIGEST_MISMATCH`, larger than the artifact limit → excluded `RESOURCE_LIMIT`.
- [ ] AC-13: Given resolved report bytes, then they are verified with PROJ-6 using the PROJ-8 key lookup of the validated policy; failures exclude the report with the PROJ-6 mapping (`INVALID_SIGNATURE`, `UNTRUSTED_ISSUER`, or `INVALID_VALUE`/`INVALID_TIME` for a structurally invalid payload).
- [ ] AC-14: Given an authenticated report that declares extensions, then it is excluded with `UNSUPPORTED_EXTENSION`.
- [ ] AC-15: Given a report that fails step 2, then no later step inspects its content; it is recorded with exactly the first failing reason.

### Step 3: subject and scope (§4.4, §4.5)
- [ ] AC-16: Given an authenticated report whose asset binding differs from the request's in any of `assetId`, `representationId`, `snapshotId`, `digestKind`, `digest` (exact), then it is excluded with `SUBJECT_MISMATCH`.
- [ ] AC-17: Given an authenticated report whose `scope` differs from the request's, then it is excluded with `SCOPE_MISMATCH`.

### Step 4: time (§6.1, §6.2, §10.2)
- [ ] AC-18: Given `evaluatedAt` before `validFrom`, then `NOT_YET_VALID`; given `evaluatedAt` equal to or after `validUntil`, then `EXPIRED`; `evaluatedAt` equal to `validFrom` is valid.
- [ ] AC-19: Given `startedAt` after `endedAt`, `endedAt` after `issuedAt`, or `issuedAt` after `evaluatedAt`, then `INVALID_TIME`; the first two make the payload invalid already in AC-13 (PROJ-4 AC-26, revised 2026-12-04), so the report is not authenticated.
- [ ] AC-20: Given a report failing several checks of steps 3 and 4, then all their reasons are recorded, ordered `SUBJECT_MISMATCH`, `SCOPE_MISMATCH`, `NOT_YET_VALID`/`EXPIRED`, `INVALID_TIME`; freshness is not checked in this feature.

### Step 5: duplicates and equivocation (§10.1, §10.2)
- [ ] AC-21: Given the same `ArtifactRef` twice in `reportResources`, or two authenticated reports with the same `issuer` and `id` and JCS-equal payloads, then one is the primary – the one whose `ArtifactRef` sorts first by digest value, then `id` – and the others are recorded as "duplicate of" the primary.
- [ ] AC-22: Given two or more authenticated reports with the same `issuer` and `id` whose payloads are not JCS-equal, then all of them, including their duplicates, are quarantined with `REPORT_ID_EQUIVOCATION`.
- [ ] AC-23: Given a variant that failed step 2 (e.g. forged), then it takes no part in duplicate or equivocation detection; the authenticated variant is unaffected.
- [ ] AC-24: Given authenticated reports excluded in step 3 or 4, then they still take part in duplicate and equivocation detection, and their reasons are combined (e.g. `EXPIRED` and `REPORT_ID_EQUIVOCATION`).
- [ ] AC-25: Given the same report `id` from two different issuers, then no equivocation; given a report naming another in `corrects`, then neither is treated differently because of it.

### Inventory, limits and determinism
- [ ] AC-26: Given a prepared evaluation, then every `reportResources` entry appears exactly once in the inventory, in the request's order, with exactly one state: applicable (credential, payload bytes, key used), excluded (reasons), duplicate (primary), quarantined (reasons). _(Superseded in part by PROJ-18 AC-1 and AC-2: an entry exposes a report summary with `id` and `issuer`, not the credential, payload bytes or key.)_
- [ ] AC-27: Given the total of resolved bytes exceeding the limit at any point, then the result is only the evaluation error `RESOURCE_LIMIT`, with no inventory.
- [ ] AC-28: Given any permutation of `reportResources`, then the inventory contains the same states and reasons for the same `ArtifactRef`s, including the choice of primaries; only the listing order follows the request.
- [ ] AC-29: Given the same inputs, then the result is identical on Java 21 and 25 with any locale and time zone; the package(s) use no network, no clock and no global mutable state; file access only through the resolver passed in.

### Conformance and quality
- [ ] AC-30: Given the codes of this feature, then they are the specification's codes, except `REPORT_UNAVAILABLE`, which is documented as off-core's interim code (spec issue below).
- [ ] AC-31: Given Appendix A.1–A.4 (A.2 signed with a test key, A.3 with the matching public key) resolved through an in-memory resolver, with A.3 authorized, then the result is a prepared evaluation in which the one report is applicable.
- [ ] AC-32: Given the §15.1 cases that belong to these steps – old snapshot or different representation (`SUBJECT_MISMATCH`), `evaluatedAt` equal to `validUntil` (`EXPIRED`), reordered or identical duplicated reports (same inventory), same issuer and id with different payloads (`REPORT_ID_EQUIVOCATION`), valid pass plus invalidly signed variant (the valid one stays applicable), unsupported extension in profile or policy (`UNSUPPORTED_EXTENSION` error), a report naming an earlier one in `corrects` (both evaluated on their own) – then each yields the stated result; each test names §15.1 and the case.
- [ ] AC-33: Given each rule of §10.1 and §10.2 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: Request with `"profile"` and `"trustPolicy"` pinning the same bytes → profile invalid (`type` is `TrustPolicy`) → `INVALID_PROFILE`; policy valid.
- EC-2: Authorized set contains the policy, but the resolver returns other bytes → `POLICY_UNAVAILABLE` (digest mismatch), never the other bytes.
- EC-3: Policy invalid and profile invalid → both errors returned; no cross-check.
- EC-4: A report signed by an issuer not in the policy → excluded `UNTRUSTED_ISSUER`; it takes no part in deduplication.
- EC-5: Three variants with the same issuer and id: two JCS-equal, one different → all three quarantined.
- EC-6: Two variants with the same issuer and id that differ only in `validUntil` → not JCS-equal → both quarantined; the one whose `validUntil` has passed is also `EXPIRED`.
- EC-7: `reportResources` with 10,000 entries → processed; 10,001 → `RESOURCE_LIMIT`.
- EC-8: Report with `issuedAt` equal to `evaluatedAt` → valid.
- EC-9: Report with `startedAt` absent → only `endedAt ≤ issuedAt` (payload, AC-13) and `issuedAt ≤ evaluatedAt` are checked.
- EC-10: Request `requiredExtensions` absent, profile and policy without extensions → union empty → consistent.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`; evaluation never throws for inputs (only `OffException` from resolver I/O, which the caller handles).
- Reuses PROJ-5 to PROJ-8 and PROJ-15; does not reimplement parsing, verification, key lookup or definition checks.
- Specification issue for the missing reason code of an unresolvable report: [off-specification#19](https://github.com/open-fitness-framework/off-specification/issues/19); if it is decided before this feature is built, the factory asks in its issue.

## Open Questions
- [ ] _none_

## Product Decisions
- PROJ-9 produces a prepared evaluation (inputs plus a complete report inventory) or an evaluation error; PROJ-10 builds the decision and provides the façade (2026-11-28).
- The application passes the set of authorized trust policies; a request pinning any other policy is `POLICY_UNAVAILABLE`, even if resolvable (2026-11-28).
- Input errors are collected; an unusable policy is `POLICY_UNAVAILABLE`, an unusable profile `INVALID_PROFILE`; `ArtifactRef` ids of profile and policy are retrieval identifiers and need not equal the documents' `id` (2026-11-28).
- Per report: steps 2a–2c stop at the first failure; steps 3 and 4 collect all reasons; freshness is per requirement (PROJ-8/PROJ-10) (2026-11-28).
- `REPORT_UNAVAILABLE` for an unresolvable report, an exclusion, not an evaluation error; raised with the specification (2026-11-28).
- Duplicates and equivocation among all authenticated reports, including those excluded later; primary chosen by `ArtifactRef` order, so the result does not depend on report order; `corrects` has no effect (2026-11-28).
- Limits for the whole evaluation (10,000 reports, 256 MiB total) give an evaluation error, never a partial result; all limits come from one object passed in by the caller (2026-11-28).
- Revision 2026-12-04 (off-specification#33): `startedAt ≤ endedAt ≤ issuedAt` is a rule of the report body; a report breaking it is excluded with `INVALID_TIME` during verification (AC-13) and not authenticated. Step 3 only checks `issuedAt ≤ evaluatedAt` (AC-19, EC-9). Done as a direct pull request.
- Superseded in part by PROJ-18 (2026-12-10): inventory entries expose a report summary (`id`, `issuer`) in place of the `VerifiedReport`, so that an evaluation does not keep every authenticated report in full (off-core#89); states, reasons and primaries are unchanged (AC-26 superseded in part by PROJ-18 AC-1 and AC-2).
