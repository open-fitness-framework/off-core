# PROJ-13: Conformance Adapter CLI

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-10 (`Evaluator`), PROJ-11 (report issuing), PROJ-6 (verification, software signer), PROJ-7 (supported definitions, plug-in interface), PROJ-8 (key lookup), PROJ-4/PROJ-15 (readers), PROJ-5 (`artifacts.json` resolver, JCS): all must be merged before this feature is built.
- Basis: the adapter protocol in the `off-conformance` briefing (§4.1 conformance classes, §4.4 adapter protocol). The protocol and the case format are not yet specified in `off-conformance`; this feature implements a provisional reading, proposed to `off-conformance` (issue linked below).
- Followed by PROJ-14 (release). PROJ-12 runs the specification's examples through the library directly and needs no adapter plug-ins.

## User Stories
- As the `off-conformance` runner I want to call off-core through one executable with `evaluate`, `verify`, `validate`, `sign` and `info`, reading only the case directory and writing one result file, so that off-core can be tested like any other implementation.
- As a maintainer of off-core I want the adapter to be deterministic and to separate harness failures from test results, so that CI shows real conformance problems, not tooling noise.
- As a third-party implementer I want off-core's adapter to show a concrete reading of the protocol, so that I can build mine the same way.

## Out of Scope
- The `off-conformance` runner, case format, fixtures and expectations (separate repository).
- Network access of any kind; timeouts (enforced by the runner).
- Extensions E1–E5 and their conformance classes.
- Plug-ins for the guides' definitions (not needed: cases declare them in `supportedDefinitions` for generic support); domain plug-ins in the library.
- Any server mode or interactive use.
- Publishing the adapter (PROJ-14).

## Acceptance Criteria

### Protocol and process
- [ ] AC-1: Given the built `off-conformance-adapter` module, then `./mvnw -B package` produces one runnable artifact, and `java -jar <artifact> <command> …` runs the adapter; a launcher script `off-conformance-adapter/bin/off-conformance-adapter` (POSIX shell) wraps it.
- [ ] AC-2: Given the commands `evaluate --case <dir> --out <file>`, `verify --case <dir> --out <file>`, `validate --case <dir> --out <file>`, `sign --case <dir> --out <file>` and `info --out <file>`, then each writes exactly one result to `<file>` and exits with 0; nothing is written to stdout; diagnostics go to stderr.
- [ ] AC-3: Given an unknown command, missing or extra options, a missing case directory or `case.json`, a missing `inputs` member, an input `ArtifactRef` not in the index, or an index or input file failing its digest, then the adapter writes no result file and exits with 2, with a message on stderr.
- [ ] AC-4: Given an unexpected internal error, then the adapter exits with 3, with the exception class and message on stderr and no stack trace on stdout; a partially written result file is removed.
- [ ] AC-5: Given any command, then the adapter reads only the case directory (`case.json`, the index, files listed in the index) and writes only `<file>`; it uses no network.
- [ ] AC-6: Given `--pretty`, then the JSON result is indented for humans; without it the result is JCS (UTF-8, no BOM, no trailing newline). `sign` always writes the JWS bytes.

### Case directory (provisional, proposed to off-conformance)
- [ ] AC-7: Given a case directory, then the adapter reads `case.json` (strict JSON, PROJ-3) and its `inputs` object, and the artifact index at `inputs.artifacts` (default `artifacts.json`, the PROJ-5 format); every artifact is resolved through the PROJ-5 local-directory resolver with digest verification; members of `case.json` other than `inputs` are ignored.
- [ ] AC-8: Given the documented `inputs` per command – `evaluate`: `request`, optional `authorizedTrustPolicies`, optional `supportedDefinitions`; `verify`: `report`, `trustPolicy`; `validate`: `object`, `type`; `sign`: `reportBody`, `id`, `issuer`, `validFrom`, optional `validUntil`, `kid`, `privateKey` – then each `ArtifactRef` must be in the index and every other value must have the documented type; otherwise exit 2 (AC-3).

### evaluate (class core-evaluator)
- [ ] AC-9: Given `evaluate`, then the adapter runs the PROJ-10 `Evaluator` with the case's resolver, the authorized policies (`authorizedTrustPolicies`, default: the request's `trustPolicy`), the supported definitions (AC-17) and the default limits, and writes the decision.
- [ ] AC-10: Given a decision written by `evaluate`, then `id` is `urn:off-core:decision:` followed by the SHA-256 hex of the request bytes, `decidedAt` equals the request's `evaluatedAt`, and `evaluator` is `urn:off-core:conformance-adapter` with the off-core version; the same case always gives byte-identical output.
- [ ] AC-11: Given a request that cannot be resolved or read, then the decision is an evaluation error (PROJ-10), not a harness failure; `decidedAt` is then the request's `evaluatedAt` when the bytes are a JSON object whose `evaluatedAt` is a valid timestamp (OFF §11: `decidedAt` MUST NOT precede `evaluatedAt`), otherwise `1970-01-01T00:00:00Z`, documented as the placeholder for an unknown `evaluatedAt` (revised 2026-12-04).

### verify (class core-verifier)
- [ ] AC-12: Given `verify`, then the report JWS is verified (PROJ-6) with the key lookup of the given policy (PROJ-8), and the result is `{"accepted": true}` or `{"accepted": false, "reasons": [<spec reason codes>], "details": [{"code": <off-core code>, "pointer": <pointer or "">}]}`, with `reasons` distinct and in the order of `details`.
- [ ] AC-13: Given a policy that is invalid (PROJ-15), then `{"accepted": false, "reasons": ["POLICY_UNAVAILABLE"], …}`.

### validate (class core-validator)
- [ ] AC-14: Given `validate` with `type` one of `FitnessProfile`, `AssertionDefinition`, `TrustPolicy`, `EvaluationRequest`, `FitnessDecision`, `FitnessReport` (report body), `FitnessReportCredential`, then the object is read with the matching PROJ-4/PROJ-15 reader, and the result is `{"valid": true}` or `{"valid": false, "errors": [{"code": <spec reason code>, "detail": <off-core code>, "pointer": …}]}` in the reader's order; a violation without a spec reason code of its own is reported with `INVALID_VALUE` for every type, never with `INVALID_PROFILE`, `INVALID_REQUEST` or `POLICY_UNAVAILABLE` (OFF §4.1, revised 2026-12-02); an unknown `type` is exit 2.

### sign (class core-issuer)
- [ ] AC-15: Given `sign`, then the report body is read (PROJ-4), the credential is built with `id`, `issuer`, `validFrom`, `validUntil`, the software signer is created from the `privateKey` JWK (PROJ-6), and the JWS bytes are written (PROJ-11 issuing).
- [ ] AC-16: Given an invalid report body or credential fields, then exit 2 with the violations on stderr (an issuer case gives valid inputs; invalid input is a harness failure).

### Supported definitions and info
- [ ] AC-17: Given `evaluate` with `supportedDefinitions`, then each listed definition is resolved from the index and supported "generic only" (PROJ-7), except definitions for which the adapter has a plug-in, which are supported with that plug-in; definitions not listed are unsupported.
- [ ] AC-18: Given the adapter, then it contains exactly one plug-in in this feature: the §7.3 example definition (height completeness), with the behaviour of the PROJ-7 test plug-in (PROJ-7 AC-27); plug-ins live in the adapter module, not in `off-core`.
- [ ] AC-19: Given `info`, then the result is `{"name": "off-core", "version": <version>, "specVersion": "0.3-draft", "protocolVersion": 1, "classes": ["core-evaluator", "core-verifier", "core-validator", "core-issuer"], "supportedDefinitions": [<ArtifactRef of each plug-in definition>], "genericSupport": "case-declared", "extensions": []}` (`protocolVersion` added 2026-12-02, #74).

### Conformance and quality
- [ ] AC-20: Given sample case directories in the adapter's test resources – Appendix A end to end (evaluate → A.5 outcomes), one valid and one tampered JWS (verify), one valid and one invalid profile (validate), one sign case checked by Nimbus – then each produces the expected result file and exit code.
- [ ] AC-21: Given the same case twice, on Java 21 and 25, with any locale and time zone, then the result files are byte-identical (except `sign`, whose signature differs but verifies).
- [ ] AC-22: Given the adapter module, then its coverage reaches at least 80 % lines and 70 % branches (raised from 0 %), and all other gates pass.
- [ ] AC-23: Given `evaluate`, then the decision has `type` `FitnessDecision`, `specVersion` `0.3-draft` and a `request` equal to the case's `inputs.request` (`id` and digest), for a completed evaluation and for an evaluation error alike; the off-conformance runner checks these three members on every decision (added 2026-12-02, #74).
- [ ] AC-23: Given `docs/design-system.md` (CLI section) after the human's update, then the adapter follows it exactly; the factory does not change that document or any `spec.md`.

## Edge Cases
- EC-1: `--out` in a directory that does not exist → exit 2.
- EC-2: `--out` pointing into the case directory → allowed; the file is overwritten.
- EC-3: `evaluate` with an index entry for the policy but `authorizedTrustPolicies: []` → exit 2 (the `Evaluator` needs at least one authorized policy).
- EC-4: `evaluate` where the request pins a profile missing from the index → decision with `INVALID_PROFILE` (part of the evaluation, not a harness failure).
- EC-5: `verify` with an `alg: none` JWS → `{"accepted": false, "reasons": ["INVALID_SIGNATURE"], …}`.
- EC-6: `validate` with `type` `FitnessReport` and a full credential as object → `{"valid": false, …}` with `UNKNOWN_MEMBER` details.
- EC-7: `sign` with a `privateKey` that is not P-256 → exit 2.
- EC-8: `info --case x` → exit 2 (no case for `info`).

## Technical Requirements (optional)
- picocli, as in `docs/stack.md`; the adapter is a separate module (`off-conformance-adapter`), `off-core` gets no CLI or file code beyond PROJ-5.
- Provisional case layout and result formats proposed in [off-conformance#3](https://github.com/open-fitness-framework/off-conformance/issues/3) (building on the `artifacts.json` proposal in [off-conformance#2](https://github.com/open-fitness-framework/off-conformance/issues/2)); if `off-conformance` specifies a different protocol before this feature is built, the factory asks in its issue.

## Open Questions
- [ ] _none_

## Product Decisions
- The protocol of the `off-conformance` briefing (§4.4) is binding: `--case`/`--out`, exit 0 only when a result was written; `docs/design-system.md` is updated by the human to match (results to `--out` as JCS, stdout empty, exit 2 usage/case error, 3 internal error) (2026-11-28).
- off-core does not wait for the `off-conformance` case format; it implements a minimal provisional reading of `case.json` per command and proposes it (2026-11-28).
- `evaluate` derives decision `id`, `decidedAt` and evaluator identity deterministically, so output is byte-identical per case (2026-11-28).
- `verify` and `validate` report spec reason codes plus off-core detail codes with pointers (2026-11-28).
- Invalid case content is a harness failure (exit 2); failures of artifacts pinned by a request are part of the evaluation (2026-11-28).
- Definitions are supported "generic only" when the case lists them; plug-ins for specification examples live in the adapter module (only the §7.3 example; revised 2026-11-29: the guides need no plug-ins, see PROJ-12); `info` reports plug-in definitions and `genericSupport: case-declared` (2026-11-28).
- Revision for #74: off-conformance published the adapter protocol as a versioned document ([`docs/adapter-protocol.md`](https://github.com/open-fitness-framework/off-conformance/blob/main/docs/adapter-protocol.md), version 1 = the reading of off-conformance#3 plus `protocolVersion` in `info`). The adapter declares `"protocolVersion": 1` (AC-19); nothing else in the protocol changes. AC-23 makes explicit what the runner checks on every decision. Done as a direct pull request instead of a factory run, because it is one member and one test (2026-12-02).
- Revision for off-specification#31: `validate` reported violations without a spec reason code with an object-level code (INVALID_PROFILE for profiles and definitions, POLICY_UNAVAILABLE for policies, INVALID_REQUEST for requests). OFF §4.1 now says an object rejected under §4.1 or §4.2 is reported by its defect, INVALID_VALUE or INVALID_TIME, and the object-level codes only name the input that makes an evaluation fail (§10.1). `validate` therefore reports INVALID_VALUE for all of them (AC-14); `evaluate` and `verify` keep the object-level codes. Found by the off-conformance validator cases (PROJ-8), done as a direct pull request (2026-12-02).
- Revision for off-conformance PROJ-15: the runner now checks on every evaluator result that `decidedAt` does not precede a valid `evaluatedAt` of the case's request (OFF §11, statement 11-1), also for error decisions. `evaluate` used the placeholder `1970-01-01T00:00:00Z` for every request it could not read, which failed the cases whose request is invalid only because of an unsupported extension. It now takes `evaluatedAt` from the bytes when they are a JSON object with a valid timestamp there (AC-11). Done as a direct pull request (2026-12-04).
