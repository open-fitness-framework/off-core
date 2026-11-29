# QA Report: PROJ-11 Producer Helpers for Reports, Requests and Pre-flight Checks (#58)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-29 · **Branch:** `factory/58`

## Result
**Production-ready:** Yes
- Acceptance criteria: 20 of 20 passed
- Edge cases: 6 of 6 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (one documentation inaccuracy found and fixed, see below)

## Acceptance criteria
- ✅ AC-1: definition and parameters are the requirement's statement objects (JCS-equal); `test` for expected `boolean`, else `measurement`; `Records.start(req, id, kind)` overrides (`RecordsTest.statementCopied`, `kindFromCondition`, `kindOverride`).
- ✅ AC-2: passed, failed, cantTell(EXECUTION_ERROR), cantTell(INCONCLUSIVE), cantTell, inapplicable, untested build valid test records without `executionStatus`/`value` (`testShortForms`).
- ✅ AC-3: completed (with and without `details`), error, inconclusive, notExecuted, inapplicable build valid measurement records (`measurementShortForms`).
- ✅ AC-4: records match the requirement they were started from; evidence/limitations/assertedBy/details settable; `build()` reports PROJ-4 codes (`INVALID_LOCAL_ID`, `RECORD_FORM_MISMATCH`, `INVALID_URI`); the A.2 records are reproduced exactly (`appendixRecords`).
- ✅ AC-5: `resource.digest` = SHA-256 of the bytes, verifies with `Digests.verify`; violations at `/id`, `/resource/id`, `/href` (`EvidenceItemsTest`).
- ✅ AC-6: JWS header is exactly the JCS header, payload exactly the JCS credential (= A.2); `ArtifactRef` = retrieval id + SHA-256 of the JWS; credential violations returned, signer not called (`ReportIssuerTest`).
- ✅ AC-7: `ReportVerifier.verify` with the signer's public key succeeds; `ArtifactRef` verifies the JWS bytes.
- ✅ AC-8: a signer whose signature does not verify with its own key → `IllegalStateException`, no JWS.
- ✅ AC-9: request plus in-memory resolver; profile, policy, every report (and the request itself) resolvable (`RequestAssemblerTest.resolver`).
- ✅ AC-10: `ArtifactRef`s with given ids and SHA-256, report order kept, `purpose` = profile `purpose.id`, `requiredExtensions` omitted when empty.
- ✅ AC-11: invalid profile/policy → violations with `/profile`, `/trustPolicy` prefixes; report bytes (even empty) not inspected.
- ✅ AC-12: pre-flight runs the PROJ-10 `Evaluator` with exactly the given policy authorized; A.1–A.3 → `FIT`.
- ✅ AC-13: `id` = `urn:off-core:preflight:` + SHA-256 of the request JCS (= `request.digest`), `decidedAt` = `evaluatedAt`, evaluator `urn:off-core:preflight` / `0.1.0-SNAPSHOT`; two runs give identical JCS bytes.
- ✅ AC-14: self-policy id = `urn:off-core:self-policy:` + SHA-256 of `{"crv":"P-256","kty":"EC","x":…,"y":…}`, version `self`, one issuer, one ES256 key under the kid, exactly the given definitions.
- ✅ AC-15: with a self-policy the line is the last limitation, after the two standard lines and after evaluator-added lines (duplicates case).
- ✅ AC-16: subject/scope from the first report; a second report for another snapshot is excluded with `SUBJECT_MISMATCH` (and vice versa); undecodable first report → `MALFORMED_JWS /reports/0`; unreadable payload → its codes under `/reports/0`; invalid profile+policy+report reported together.
- ✅ AC-17: no `Signer` is called during self-policy creation or pre-flight (counting signer); tampered signature, `alg: none` without signature and a wrong key all give `INVALID_SIGNATURE` exclusions as in a real evaluation.
- ✅ AC-18: `ProduceQualityTest`: no network, file system, clock, randomness or non-final static fields in `produce`; façades have only static constants; all instance fields final; `RecordDraft` immutable.
- ✅ AC-19: `ProducerAppendixATest`: A.2 records rebuilt from A.1 with the helpers (equal to A.2), issued with test key 1, pre-flight against A.1 + A.3 at 2026-11-28T12:00:00Z → `requirementResults` byte-identical to A.5.
- ✅ AC-20: 50 tests in `produce`; every short form and failure path covered; `./mvnw -B verify` green, coverage gates met (produce: 1 of 284 lines and 4 of 76 branches uncovered).

## Edge cases
- ✅ EC-1: boolean expected on the completeness (measurement) definition starts `test`; override to `measurement` builds a valid record.
- ✅ EC-2: record with `{"attribute": "width"}` → `PARAMETERS_MISMATCH` in `height-completeness`'s `excludedTrace`.
- ✅ EC-3: `evaluatedAt` 2026-11-01 (before `validFrom`) → `NOT_YET_VALID` at every requirement.
- ✅ EC-4: no reports → `IllegalArgumentException`.
- ✅ EC-5: self-policy without definitions → `IllegalArgumentException`.
- ✅ EC-6: same report bytes twice → two equal `ArtifactRef`s kept.

## Findings
- **Fixed (docs):** the pre-flight Javadoc claimed an `IllegalArgumentException` for an `evaluatedAt` with fractional seconds; actually the request reader reports `INVALID_TIMESTAMP` at `/evaluatedAt` first. Javadoc corrected, test `fractionalEvaluatedAt` added.
- **Note:** a report signed with another key under the trusted `kid` is excluded with `INVALID_SIGNATURE` (not `UNTRUSTED_ISSUER`), which is the PROJ-6/PROJ-9 behaviour; the pre-flight reproduces it unchanged.
- **Not reachable today:** the `requiredExtensions` union is only non-empty with extension-declaring profiles/policies, which the core-only reader rejects (`UNSUPPORTED_EXTENSION`); the code path is in place for later versions.

## Security
- The pre-flight decodes the first report's payload without verifying it, but uses it only for subject/scope of the request; trust decisions come exclusively from the evaluation (verified with tampered, unsigned and wrong-key reports).
- The self-policy label is attached by the `urn:off-core:self-policy:` id prefix; it only adds a caveat and never removes or relaxes a check.
- No keys, secrets, network, file access or clock in the new code; only the published TEST ONLY keys are used in tests.

## Automated tests
- Unit: `RecordsTest`, `EvidenceItemsTest`, `ReportIssuerTest`, `RequestAssemblerTest`, `PreflightTest`, `ProducerAppendixATest`, `ProduceQualityTest` (50 tests). Full suite: `./mvnw -B verify` green.

## Screenshots
None: library feature without UI.
