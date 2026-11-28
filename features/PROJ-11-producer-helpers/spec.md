# PROJ-11: Producer Helpers for Reports, Requests and Pre-flight Checks

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-4 and PROJ-15 (model builders), PROJ-5 (JCS, digests, `PinnedArtifact`, in-memory resolver), PROJ-6 (`Signer`, signing), PROJ-7 (supported definitions).
- PROJ-10 (`Evaluator`): the pre-flight check runs the real evaluation; must be merged before this feature is built.
- Followed by PROJ-12 (examples and guides end to end), PROJ-13 (adapter `sign`).

## User Stories
- As a developer of the OFE I want to create records that are guaranteed to match a profile requirement, so that my reports are not excluded for `PARAMETERS_MISMATCH` because of a copying mistake.
- As a developer of the OFE I want to issue a signed report in one call, getting the JWS bytes and the `ArtifactRef` to publish, so that I do not have to chain model, JCS, signing and digests myself.
- As a developer of the OFC or OVA I want to assemble an evaluation request from the artifacts I hold, with all digests computed and a resolver ready to evaluate it.
- As a developer of the OFE I want to know before publishing whether a report would be accepted for a profile, with exactly the evaluator's answer, so that I can fix it first.

## Out of Scope
- New validation rules: every object is still checked by the PROJ-4/PROJ-15 builders; helpers only fill in values.
- Generating identifiers or times (`id`s, `issuedAt`, `validFrom`, `evaluatedAt`): always passed in by the caller (except the documented pre-flight URNs).
- A second evaluation logic: the pre-flight check is the PROJ-10 evaluation.
- Publishing, uploading or network access; key management; KMS/HSM signers.
- Builders for profiles and trust policies beyond PROJ-15 (except the pre-flight self-policy).
- Extensions.

## Acceptance Criteria

### Records from requirements (§5.2, §6.3)
- [ ] AC-1: Given a profile requirement and a local record `id`, when a record is started from it, then its `definition` and `parameters` are exactly the requirement's `statement` (JCS-equal), and its `kind` follows the requirement's condition: `test` for an expected `boolean` value, otherwise `measurement` (overridable explicitly).
- [ ] AC-2: Given a test record started this way, then short forms create the valid forms: passed (`earl:passed`), failed (`earl:failed`), cantTell with `EXECUTION_ERROR`, cantTell with `INCONCLUSIVE`, cantTell without reason, inapplicable, untested; none sets `executionStatus` or `value`.
- [ ] AC-3: Given a measurement record started this way, then short forms create completed with a typed value (and optional `details`), and `error`, `inconclusive`, `notExecuted`, `inapplicable` without value.
- [ ] AC-4: Given a record created by the helpers, when the record is matched against the requirement it was started from (PROJ-10 matching rule), then it matches exactly; `evidence`, `limitations`, `assertedBy` and `details` can be set, and `build()` runs the PROJ-4 checks.

### Evidence items (§6.4)
- [ ] AC-5: Given the bytes of an evidence artifact, its `id`, `href`, `mediaType`, `role` and a local evidence `id`, when an evidence item is created, then `resource.digest` is the SHA-256 of exactly those bytes (PROJ-5), and the item passes the PROJ-4 checks.

### Issuing a report (§6.1, §8.1)
- [ ] AC-6: Given a valid report body, a report `id`, `issuer`, `validFrom`, optional `validUntil`, a `Signer`, a `kid` and a retrieval `id` for the JWS, when the report is issued, then the result is a `Validation` holding the JWS bytes (PROJ-6, JCS header and payload) and an `ArtifactRef` (retrieval `id`, SHA-256 of the JWS bytes), or the violations of building the credential.
- [ ] AC-7: Given an issued report, then PROJ-6 verification with the signer's public key succeeds, and the `ArtifactRef` verifies against the JWS bytes (PROJ-5).
- [ ] AC-8: Given a signer that fails the PROJ-6 self-check, then the `IllegalStateException` of PROJ-6 propagates; no JWS is returned.

### Assembling a request (§9)
- [ ] AC-9: Given profile bytes, trust policy bytes and report JWS bytes, each with a retrieval `id`, plus request `id`, subject, scope and `evaluatedAt`, when a request is assembled, then the result is a `Validation` holding the request and an in-memory resolver (PROJ-5) that contains exactly these artifacts.
- [ ] AC-10: Given an assembled request, then `profile`, `trustPolicy` and `reportResources` are `ArtifactRef`s with the given retrieval `id`s and the SHA-256 of the given bytes; `reportResources` keeps the given order; `purpose` is the profile's `purpose.id`; `requiredExtensions` is the union of profile and policy, omitted when empty.
- [ ] AC-11: Given profile or policy bytes that are not valid (PROJ-15), then the result is the violations, with pointers prefixed by the artifact's role (`profile`, `trustPolicy`); report bytes are not inspected (the evaluation does that).

### Pre-flight check
- [ ] AC-12: Given profile bytes, trust policy bytes, signed report JWS bytes, the supported definitions and `evaluatedAt`, when a pre-flight check runs, then it assembles the request (AC-9) with the report's own subject and scope, authorizes exactly the given policy, runs the PROJ-10 `Evaluator` and returns the `FitnessDecision`.
- [ ] AC-13: Given a pre-flight decision, then its `id` is `urn:off-core:preflight:` followed by the SHA-256 hex of the request's JCS bytes, `decidedAt` equals `evaluatedAt`, and the evaluator identity is off-core's (`urn:off-core:preflight`, the off-core version); the same inputs give a byte-identical decision.
- [ ] AC-14: Given an issuer, a `Signer` and the definitions of the records to check, when a self-policy is created, then it is a valid `TrustPolicy` with `id` `urn:off-core:self-policy:` followed by the SHA-256 hex of the signer's public key JWK (JCS), `version` `self`, one trusted issuer with the signer's public key under the given `kid` and exactly the given definitions.
- [ ] AC-15: Given a pre-flight check with a self-policy, then the decision's `limitations` contain, after the standard lines, "Pre-flight with a self-generated trust policy; acceptance by a consumer is not established."
- [ ] AC-16: Given the reports, then the request's subject and scope are read from the first report's payload (decoded and read with PROJ-4, only to assemble the request; trust comes from the evaluation); reports with other subjects or scopes are excluded with `SUBJECT_MISMATCH`/`SCOPE_MISMATCH` as in a real evaluation. If the first report's payload cannot be decoded or read, or the profile or policy is invalid (AC-11), the pre-flight check returns those violations instead of a decision.
- [ ] AC-17: Given a pre-flight check, then it never signs anything; unsigned or tampered input fails verification exactly as in a real evaluation.

### Quality
- [ ] AC-18: Given the helpers, then they are stateless, thread-safe and use no network, no file system, no clock and no global mutable state.
- [ ] AC-19: Given Appendix A: the A.2 records rebuilt from the A.1 requirements with the record helpers, the report issued with a test key, and a pre-flight check against A.1 and A.3 (test key) at `2026-11-28T12:00:00Z`, then the decision's requirement results equal those of Appendix A.5.
- [ ] AC-20: Given each helper, then tests cover every short form and failure path, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: Requirement with expected `boolean` but a measurement definition (`valueType` `boolean`) → the helper starts a `test` record by default; the caller overrides the kind to `measurement`.
- EC-2: Pre-flight with a report whose record copies the requirement but changes one parameter → decision shows `PARAMETERS_MISMATCH` in that requirement's `excludedTrace`.
- EC-3: Pre-flight at an `evaluatedAt` before the report's `validFrom` → `NOT_YET_VALID` in every requirement's `excludedTrace`.
- EC-4: Pre-flight with no reports → `IllegalArgumentException`: subject and scope of the request are taken from the reports, so at least one is required.
- EC-5: Self-policy with no definitions → `IllegalArgumentException` (a policy needs non-empty `allowedDefinitions`).
- EC-6: Assembling a request with the same report bytes twice → both `ArtifactRef`s kept; the evaluation counts them as duplicates.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`; helpers are entry points on small façades (`produce` package).
- Reuses PROJ-4 to PROJ-7, PROJ-10 and PROJ-15; does not reimplement checks, signing or evaluation.

## Open Questions
- [ ] _none_

## Product Decisions
- PROJ-11 provides workflow helpers on top of the existing builders: records from requirements, evidence items from bytes, issuing a report in one step, assembling a request with a resolver, and a pre-flight check (2026-11-28).
- The pre-flight check is a dry run of the real PROJ-10 evaluation, so producers get exactly the evaluator's answer; PROJ-11 therefore depends on PROJ-10 (2026-11-28).
- Pre-flight inputs: profile, policy (the consumer's if available), signed reports, supported definitions, `evaluatedAt` from the caller; decision `id` and evaluator identity are documented URNs, `decidedAt` = `evaluatedAt` (2026-11-28).
- A self-policy is available as a fallback and is labelled in the decision's `limitations` as not establishing consumer acceptance (2026-11-28).
- No identifiers or times are generated, except the documented pre-flight URNs (2026-11-28).
