# Design: PROJ-11 Producer Helpers for Reports, Requests and Pre-flight Checks

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core.produce                    (new, exported) producer helpers on top of the builders
    +-- Records                        façade: start(requirement, id[, kind]) → RecordDraft
    +-- RecordDraft                    immutable draft of an AssertionRecord: statement copied,
    |                                  short forms (passed, failed, cantTell, inapplicable,
    |                                  untested, completed, error, inconclusive, notExecuted),
    |                                  evidence / limitations / assertedBy / details, build()
    +-- EvidenceItems                  façade: item(id, artifactBytes, href, mediaType, role[,
    |                                  description]) → Validation<EvidenceItem>
    +-- ReportIssuer                   façade: issue(body, id, issuer, validFrom, validUntil,
    |                                  signer, kid, retrievalId) → Validation<IssuedReport>
    +-- IssuedReport                   credential, JWS bytes, ArtifactRef of the JWS
    +-- ArtifactBytes                  retrieval id + bytes of one artifact (input value)
    +-- RequestAssembler               façade: assemble(requestId, subject, scope, evaluatedAt,
    |                                  profile, trustPolicy, reports) → Validation<AssembledRequest>
    +-- AssembledRequest               request, its JCS bytes and ArtifactRef, InMemoryResolver
    +-- Preflight                      façade: check(...) → Validation<FitnessDecision>;
    |                                  selfPolicy(issuer, signer, kid, definitions)
    +-- OffCoreVersion (generated)     package-private constant with the Maven project version
```

## B) Data model
Nothing is stored. All helpers are static methods of final classes without fields; the results
are immutable values (`RecordDraft` returns a new draft on every change, byte arrays are copied in
and out). Inputs and outputs:
- **Record draft:** id, kind, the requirement's `statement.definition` and `parameters` (the same
  objects, hence JCS-equal), result / executionStatus / value, details, evidence (default `[]`),
  limitations (default `[]`), assertedBy.
- **Issued report:** `FitnessReportCredential`, JWS bytes (PROJ-6), `ArtifactRef` (retrieval id,
  SHA-256 of the JWS bytes).
- **Assembled request:** `EvaluationRequest`, its JCS bytes, its `ArtifactRef` (request id), and an
  `InMemoryResolver` holding profile, policy, every report and the request itself.
- **Pre-flight:** `FitnessDecision` from the PROJ-10 `Evaluator`.

## C) Technical decisions
- **Kind from the condition (AC-1, EC-1).** `condition.expected.type == boolean` → `test`, else
  `measurement`; `Records.start(requirement, id, kind)` overrides.
- **Short forms (AC-2, AC-3).** Test short forms set `result` and clear `executionStatus`/`value`;
  measurement short forms set `executionStatus` (and `value` for `completed`) and clear `result`.
  `inapplicable()` follows the draft's kind. No new checks: a short form of the other kind simply
  produces a record that `build()` rejects with the PROJ-4 codes (`RECORD_FORM_MISMATCH`).
- **Building = PROJ-4 (AC-4).** `RecordDraft.build()` delegates to `AssertionRecord.builder()`.
- **Evidence (AC-5).** `resource` = `{id, Digests.sha256(bytes)}`; the JSON form is read with
  `EvidenceItem.read`, so every violation (e.g. a non-HTTPS `href`) is reported at its pointer.
- **Issuing (AC-6 – AC-8).** Build the credential with its builder (violations returned as is);
  then `ReportSigner.sign` (its `IllegalArgumentException` / `IllegalStateException` propagate);
  `ArtifactRef(retrievalId, sha256(jws))`. A retrieval id that is not an absolute URI is a caller
  error (`IllegalArgumentException`, checked before signing), as in `InMemoryResolver`.
- **Assembling (AC-9 – AC-11, EC-6).** Profile and policy are read with PROJ-15
  (`FitnessProfile.read`, `TrustPolicy.read`); their violations get the pointer prefix `/profile`
  resp. `/trustPolicy` and are returned together. Report bytes are not inspected. The request is
  built as JSON and read with `EvaluationRequest.read`, so invalid ids are violations, not
  exceptions. `purpose` = profile `purpose.id`; `requiredExtensions` = profile's then the policy's
  new ones, omitted when empty; `reportResources` in the given order, duplicates kept. The resolver
  also holds the request (JCS bytes under the request id) so the result can be evaluated directly.
- **Pre-flight (AC-12 – AC-17, EC-2 – EC-4).** No reports → `IllegalArgumentException`. The first
  report's payload is base64url-decoded (compact form only, no signature check) and read with
  `FitnessReportCredential.read`; problems are returned as violations with the prefix `/reports/0`
  (`MALFORMED_JWS` for a broken compact form), together with profile/policy violations. Then
  assemble with that subject and scope, create an `Evaluator` with exactly the policy's
  `ArtifactRef` authorized, `EvaluationLimits.DEFAULTS` and identity (`urn:off-core:preflight`,
  off-core version), and evaluate with decision id `urn:off-core:preflight:<sha-256 hex of the
  request JCS bytes>` and `decidedAt = evaluatedAt`. Nothing is signed; verification, exclusions
  and reasons are exactly PROJ-10's.
- **Self-policy (AC-14, AC-15, EC-5).** `Preflight.selfPolicy(issuer, signer, kid, definitions)`
  builds `{id: urn:off-core:self-policy:<sha-256 hex of the JCS of the signer's public key JWK>,
  version: "self", trustedIssuers: [{issuer, keys: [{kid, ES256, jwk}], allowedDefinitions}]}` and
  reads it with PROJ-15 (`Validation<TrustPolicy>`); empty definitions → `IllegalArgumentException`.
  The pre-flight recognises a self-policy by the `urn:off-core:self-policy:` id prefix and appends
  the line "Pre-flight with a self-generated trust policy; acceptance by a consumer is not
  established." after all limitations the evaluator wrote.
- **off-core version (AC-13).** Generated at build time from `${project.version}` into a
  package-private constant (`templating-maven-plugin`, template under `src/main/java-templates`);
  no file or resource access at runtime, the JAR stays reproducible.
- **Quality (AC-18 – AC-20).** No fields, no clock, no I/O. Tests per helper, Appendix A rebuilt
  with the helpers (A.2 records from A.1 requirements, signed with test key 1, pre-flight against
  A.1 + A.3 at `2026-11-28T12:00:00Z`) compared with the A.5 requirement results.

## D) Dependencies
New build plugin only: `org.codehaus.mojo:templating-maven-plugin` (generates the version constant).
No new runtime library.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **Immutable `RecordDraft`** | **Alternative:** a mutable builder like the model builders |
  **Trade-off:** AC-18 asks for stateless, thread-safe helpers; one small copy per call (2026-11-29)
- **Request inside the assembled resolver** | **Alternative:** only profile, policy, reports |
  **Trade-off:** "ready to evaluate" needs the request resolvable; it is one more artifact the
  caller supplied the content of (2026-11-29)
- **Self-policy recognised by its id prefix** | **Alternative:** a separate pre-flight entry point
  taking signer and definitions | **Trade-off:** one entry point; the URN namespace is off-core's
  own; the label only adds a caveat, never removes one (2026-11-29)
- **Version via templating plugin** | **Alternative:** manifest `Implementation-Version` |
  **Trade-off:** the manifest is not available in unit tests and needs a JAR (2026-11-29)

## Implementation notes
- Built as planned in the new exported package `org.openfitnessframework.off.core.produce`: façades `Records`, `EvidenceItems`, `ReportIssuer`, `RequestAssembler`, `Preflight`; values `RecordDraft`, `ArtifactBytes`, `IssuedReport`, `AssembledRequest`; package-private `Json` helper and the generated `OffCoreVersion`.
- `EvidenceItems.item(id, resourceId, bytes, href, mediaType, role[, description])`; `ReportIssuer.issue(...)` returns `Validation<IssuedReport>` (credential, JWS, ref, and `artifact()` for the assembler).
- Pre-flight signature: `Preflight.check(profile, trustPolicy, reports, definitions, requestId, evaluatedAt)`; the request id is passed in like in AC-9. Public constants `DECISION_ID_PREFIX`, `EVALUATOR_ID`, `EVALUATOR`, `SELF_POLICY_ID_PREFIX`, `SELF_POLICY_VERSION`, `SELF_POLICY_LIMITATION`.
- A first report whose compact form is broken gives `MALFORMED_JWS` at `/reports/0`; payload violations get the prefix `/reports/0`. An `evaluatedAt` with fractional seconds is reported as `INVALID_TIMESTAMP` at `/evaluatedAt` (found in QA, Javadoc corrected).
- Build: `templating-maven-plugin` 3.2.0 (version property in the parent POM) generates `OffCoreVersion` from `off-core/src/main/java-templates`.
