# QA-Bericht: PROJ-13 Conformance Adapter CLI (#65)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Getestet am:** 2026-11-29 · **Commit:** `d85c119`, re-tested after the acceptance rework (round 2)

## Ergebnis
**Produktionsreif:** Ja
- Akzeptanzkriterien: 23 von 23 bestanden, Edge Cases 8 von 8
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (one Low hardening point found and fixed in QA, see Sicherheit)
- Checks: `./mvnw -B verify` green (off-core 1441 tests, adapter 119 unit + 4 launcher tests), actionlint green, off-core JAR reproducible.

## Akzeptanzkriterien
- ✅ AC-1: `./mvnw -B package` attaches `off-conformance-adapter-<version>-all.jar` (maven-shade-plugin, `Main-Class`). `java -jar` and `bin/off-conformance-adapter` (POSIX sh) run it. LauncherIT runs every sample case through the script in a child process.
- ✅ AC-2: all five commands write one result file and exit 0. stdout is empty and stderr is empty on success (in-process and child-process tests). ProtocolTest `oneFile` checks that only `--out` appears and the case folder is unchanged.
- ✅ AC-3: exit 2 with no file for: no or unknown command, missing/extra/repeated options, extra arguments, missing case dir or `case.json`, invalid `case.json`, missing `inputs` member, input not in the index, digest mismatch, missing or invalid index.
- ✅ AC-4: an unreadable input file (resolver I/O) gives exit 3 with `<class>: <message>` on stderr and no stack trace. A failed write gives exit 3 and leaves no file.
- ✅ AC-5: reads only `case.json`, the index and the indexed files. Index paths are confined by PROJ-5, and a symlinked `case.json` pointing outside is rejected. picocli `@`-files are off. The adapter has no network or clock code (scan).
- ✅ AC-6: JCS output (no BOM, no trailing newline). `--pretty` indents the same JSON, which re-canonicalises to identical bytes. `sign` writes the JWS also with `--pretty`.
- ✅ AC-7: `case.json` is strict JSON, only `inputs` is read (other members ignored), and `inputs.artifacts` is supported (subfolder test). Inputs are resolved with digest verification.
- ✅ AC-8: wrong types (string for ArtifactRef, object for array, number for string) → exit 2. Per-command inputs are as documented.
- ✅ AC-9: Evaluator with the case resolver, `authorizedTrustPolicies` or the request's `trustPolicy`, default limits. A non-matching authorized policy gives an evaluation error, not exit 2.
- ✅ AC-10: `id` = `urn:off-core:decision:<sha256 of request>`, `decidedAt` = `evaluatedAt`, evaluator `urn:off-core:conformance-adapter` + version. Output is byte-identical across runs.
- ✅ AC-11: an unreadable request gives an error decision with `INVALID_REQUEST` at `1970-01-01T00:00:00Z`, with or without `authorizedTrustPolicies`.
- ✅ AC-12: `{"accepted":true}` for the valid report. Rejections list distinct `reasons` in `details` order. Mapping tested per code (MALFORMED_JWS, INVALID_HEADER, UNSUPPORTED_ALGORITHM, INVALID_SIGNATURE → INVALID_SIGNATURE; UNKNOWN_KEY → UNTRUSTED_ISSUER; others per ViolationCode, context-dependent → INVALID_VALUE).
- ✅ AC-13: an invalid policy (wrong `type`, not JSON) gives `POLICY_UNAVAILABLE` with the policy's details.
- ✅ AC-14: all seven types read valid Appendix A objects as valid. Errors carry spec code, detail and pointer in reader order. Context codes per type are as approved. An unknown `type` is exit 2.
- ✅ AC-15: the sign case JWS verifies with Nimbus and with off-core (Appendix A policy). The credential equals the committed Appendix A credential. Without `validUntil`, the credential has none.
- ✅ AC-16: invalid body, non-HTTPS id, validity order, bad timestamp, bad kid, missing kid → exit 2 with violations on stderr.
- ✅ AC-17: listed definitions are generic only, unlisted ones give `UNSUPPORTED_DEFINITION`, and none listed gives NOT_ASSESSABLE. Invalid or unindexed listed definitions → exit 2.
- ✅ AC-18: exactly one plug-in, in the adapter module, bound to the Appendix A §7.3 definition (digest checked). PROJ-7 AC-27 behaviour is unit-tested. End to end, a re-signed report with a non-matching count is excluded with `INVALID_VALUE`.
- ✅ AC-19: `info` matches the specified document exactly.
- ✅ AC-20: sample cases evaluate (A.5 decision except id/decidedAt/evaluator, FIT), verify valid/tampered/alg none, validate valid/invalid profile and credential-as-report, and sign (Nimbus) give the expected files and exit 0.
- ✅ AC-21: two runs give identical bytes, also under locale `tr-TR` and zone `Pacific/Kiritimati`. For sign, the signing input is identical and the signature differs but verifies. Java 25 runs in CI.
- ✅ AC-22: adapter gate 80 % lines / 70 % branches in its POM. Actual 96.9 % lines / 94.5 % branches. All other gates pass.
- ✅ AC-23: follows `docs/design-system.md` (CLI section). No `spec.md` and not that document were changed.

## Edge Cases
- ✅ EC-1: missing `--out` directory → 2 (also `--out` naming a directory).
- ✅ EC-2: `--out` inside the case directory overwrites the file.
- ✅ EC-3: `authorizedTrustPolicies: []` → 2.
- ✅ EC-4: profile missing from the index → error decision with `INVALID_PROFILE`.
- ✅ EC-5: `alg: none` → `INVALID_SIGNATURE` (detail `UNSUPPORTED_ALGORITHM`).
- ✅ EC-6: credential as `FitnessReport` → invalid with `UNKNOWN_MEMBER` details.
- ✅ EC-7: a P-384 JWK → 2.
- ✅ EC-8: `info --case x` → 2.

## Bugs
None open.

Fixed after acceptance round 1:
- High (fixed): an error decision for a profile or policy missing from the index contained the absolute path of the case directory, so the same case gave different bytes in different places (AC-10/AC-21). The evaluator now gets a resolver whose "missing" reasons carry no path. Test: the same case in two directories gives byte-identical decisions without a local path (profile and policy).
- Low (fixed): an existing read-only `--out` file was deleted after the write failed (exit 3). Now only a file the run opened is removed. Test: the existing file stays unchanged.

## Sicherheit
- No network or clock in the adapter. Artifacts come only through the confined PROJ-5 resolver.
- Found in QA (Low, fixed): `case.json` could be a symbolic link to a file outside the case directory. It is now rejected (exit 2).
- picocli argument files (`@file`) are disabled, so no file outside the case can be read through arguments.
- The only private key is the TEST ONLY Appendix A key (already in the repo, test resources only).

## Automatisierte Tests
- Unit/in-process: ProtocolTest, SampleCasesTest, EvaluateCommandTest, VerifyCommandTest, ValidateCommandTest, SignCommandTest, HeightCompletenessPluginTest, ResultsTest (119).
- Child process: LauncherIT (4) via failsafe, runs the launcher and the runnable JAR.

## Screenshots
None: CLI without UI.
