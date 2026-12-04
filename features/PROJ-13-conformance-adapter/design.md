# Design: PROJ-13 Conformance Adapter CLI

**Spec:** [spec.md](spec.md)

## A) Components
```
off-conformance-adapter (module org.openfitnessframework.off.conformance, not exported API)
+-- bin/off-conformance-adapter     POSIX launcher: finds the runnable JAR, exec java -jar
+-- ...conformance
    +-- Main                        entry point: main(args) → System.exit(run(args, err))
    +-- Adapter                     parses the command line (picocli, programmatic CommandSpec,
    |                               no reflection), dispatches, maps failures to exit 0 / 2 / 3,
    |                               writes the result file
    +-- CaseDirectory               reads case.json (strict JSON), its `inputs`, opens the index
    |                               (PROJ-5 LocalDirectoryResolver) and resolves input
    |                               ArtifactRefs with digest verification
    +-- CaseException               "invalid case content / usage" → exit 2 (message to stderr)
    +-- EvaluateCommand             core-evaluator: PROJ-10 Evaluator, deterministic header
    +-- VerifyCommand               core-verifier: PROJ-6 ReportVerifier + PROJ-8 key lookup
    +-- ValidateCommand             core-validator: the seven PROJ-4/PROJ-15 readers
    +-- SignCommand                 core-issuer: PROJ-11 ReportIssuer + PROJ-6 SoftwareSigner
    +-- InfoCommand                 info document
    +-- Results                     result JSON (JCS) and the --pretty re-indentation
    +-- AdapterVersion (generated)  the Maven project version, from src/main/java-templates
    +-- plugins.HeightCompletenessPlugin   the §7.3 example plug-in (only plug-in)
```
`off-core` is not changed.

## B) Data model
Nothing is stored. One run reads `case.json`, the index and the files the index lists, and writes
exactly one file (`--out`).

**`case.json` `inputs`** (provisional, as proposed in off-conformance#3):

| Command | Members (other members of `inputs` are ignored) |
|---|---|
| all with a case | optional `artifacts`: path of the index, default `artifacts.json` |
| `evaluate` | `request` (ArtifactRef); optional `authorizedTrustPolicies` (array of ArtifactRef, non-empty); optional `supportedDefinitions` (array of ArtifactRef) |
| `verify` | `report` (ArtifactRef of the JWS); `trustPolicy` (ArtifactRef) |
| `validate` | `object` (ArtifactRef); `type` (string, one of seven) |
| `sign` | `reportBody` (ArtifactRef); `id`, `issuer`, `validFrom`, optional `validUntil`, `kid` (strings); `privateKey` (ArtifactRef of a test-only JWK) |

**Results** (JCS, or indented with `--pretty`):
- `evaluate`: the `FitnessDecision`.
- `verify`: `{"accepted":true}` or `{"accepted":false,"reasons":[…],"details":[{"code","pointer"}]}`.
- `validate`: `{"valid":true}` or `{"valid":false,"errors":[{"code","detail","pointer"}]}`.
- `sign`: the JWS bytes (never pretty).
- `info`: `{"name","version","specVersion","classes","supportedDefinitions","genericSupport","extensions"}`.

## C) Technical decisions
- **Runnable artifact (AC-1).** `maven-shade-plugin` attaches `off-conformance-adapter-<version>-all.jar`
  (all runtime dependencies, `Main-Class`, `Multi-Release: true`; `module-info.class` and signature
  files of dependencies dropped, it runs on the class path). The plain module JAR stays the main
  artifact for PROJ-14. The launcher `bin/off-conformance-adapter` uses `$OFF_ADAPTER_JAR` if set,
  otherwise the `*-all.jar` in `../target/` next to the script, and `exec java -jar`.
- **Command line (AC-2, AC-3, EC-8).** picocli's programmatic API (`CommandSpec`), so no reflection
  and no `opens`. Each subcommand declares exactly its options (`--case` and `--out` required for
  the four case commands, only `--out` for `info`, `--pretty` everywhere). Unknown command, no
  command, unknown or repeated options, extra positional arguments → picocli `ParameterException`
  → message on stderr, exit 2. No `--help`/`--version` (they would print to stdout). picocli's own
  stdout writer is pointed at stderr as a safeguard.
- **Exit codes (AC-2 – AC-4).** `CaseException` → 2. Any other exception or `Error` (including I/O
  errors of the resolver and of writing `--out`) → 3 with `<class>: <message>` on stderr, no stack
  trace, and a partially written `--out` is deleted. 0 only after the file is written.
- **stderr noise.** The JSON Schema library logs through SLF4J without a provider; `Main.main` sets
  `slf4j.internal.verbosity=ERROR` (unless set) so SLF4J's "no providers" warning does not appear.
- **Output file (EC-1, EC-2, AC-5).** The parent directory of `--out` must exist (else exit 2, checked
  before any work). The result is computed fully in memory, then written with one
  `Files.write(out, bytes)` (create or truncate) — no temporary files. `--out` inside the case
  directory simply overwrites.
- **Case reading (AC-3, AC-7, AC-8).** Missing case directory or `case.json` → 2. `case.json` is read
  with `OffJson.parse` (strict); not an object, no `inputs` object, a missing or wrongly typed member
  → 2. Members of `case.json` other than `inputs` and members of `inputs` that the command does not
  use are ignored (protocol forward-compatibility).
- **Index location (assumption).** `inputs.artifacts` must be a confined relative path whose last
  segment is `artifacts.json` (e.g. `artifacts.json`, `shared/artifacts.json`), because the PROJ-5
  `LocalDirectoryResolver` reads its index under that fixed name; its directory is the resolver
  root. Any other value, a missing index file or an invalid index → 2. off-core is not changed.
- **Inputs (AC-3).** Every input `ArtifactRef` is resolved with `VerifiedResolution` over the
  case's `LocalDirectoryResolver` (default byte limit); not found, digest mismatch or resource
  limit → 2. Artifacts pinned *by a request* (profile, policy, reports) are not inputs; the
  `Evaluator` resolves them and reports problems in the decision (EC-4).
- **evaluate (AC-9 – AC-11, AC-17, EC-3).**
  - The request input is resolved by the adapter first (missing / mismatched → 2, approved
    assumption: AC-3 before AC-11). If the bytes read as a valid `EvaluationRequest` (same reader
    and limits as the `Evaluator`), `decidedAt` = its `evaluatedAt`; otherwise `decidedAt` = the
    `evaluatedAt` of the bytes when they are a JSON object with a valid timestamp there, else
    `1970-01-01T00:00:00Z` (placeholder), and the `Evaluator` returns its error decision.
  - `id` = `urn:off-core:decision:` + SHA-256 hex of the request bytes; `evaluator` =
    `{"id":"urn:off-core:conformance-adapter","version":<AdapterVersion>}`.
  - Authorized policies: `authorizedTrustPolicies` (each resolved as input; `[]` → 2), else the
    request's `trustPolicy`. For an unreadable request without `authorizedTrustPolicies` there is no
    policy to take; a placeholder `ArtifactRef` (`urn:off-core:conformance-adapter:no-policy`,
    SHA-256 of the empty string) satisfies the `Evaluator`'s "at least one", it is never reached
    because evaluation stops at the request.
  - Supported definitions: each listed `ArtifactRef` is resolved as an input (→ 2 on failure) and
    declared "generic only", except the plug-in's exact reference, declared with the plug-in. An
    invalid set (e.g. `DEFINITION_ID_MISMATCH`, invalid definition) → 2. Absent → empty set.
  - `EvaluationLimits.DEFAULTS`.
- **verify (AC-12, AC-13, EC-5).** Policy invalid (`TrustPolicy.read`) → `accepted:false`,
  `reasons:["POLICY_UNAVAILABLE"]`, `details` = the policy's violations. Otherwise
  `ReportVerifier.verify(jws, TrustPolicies.keyLookup(policy))`. Per violation: `UNKNOWN_KEY` →
  `UNTRUSTED_ISSUER`; the other signature codes → `INVALID_SIGNATURE`; every other code → its
  `ViolationCode` mapping, `INVALID_VALUE` for context-dependent codes (same rule as PROJ-10
  report exclusion). `reasons` = distinct mapped codes in `details` order.
- **validate (AC-14, EC-6) — approved assumption.** `code` = the `ViolationCode` spec mapping;
  context-dependent codes get the type's code: `EvaluationRequest` → `INVALID_REQUEST`,
  `FitnessProfile`/`AssertionDefinition` → `INVALID_PROFILE`, `TrustPolicy` →
  `POLICY_UNAVAILABLE`, others → `INVALID_VALUE`. `detail` = off-core code, `pointer` as read.
  Reader order is kept. `FitnessReport` reads a report body, `FitnessReportCredential` the JSON
  credential. Unknown `type` → 2.
- **sign (AC-15, AC-16, EC-7).** Body via `FitnessReport.read` (invalid → 2, violations on stderr);
  `validFrom`/`validUntil` via `Timestamps.parse` (invalid → 2); signer via
  `SoftwareSigner.fromJwk` (UTF-8 text; `IllegalArgumentException`, e.g. not P-256 → 2);
  `ReportIssuer.issue(body, id, issuer, validFrom, validUntil, signer, kid, retrievalId = id)`;
  credential violations or a non-HTTPS `kid` (`IllegalArgumentException`) → 2. Output: JWS bytes.
- **info (AC-19).** `supportedDefinitions` = `[ArtifactRef of the §7.3 plug-in]`, version from
  `AdapterVersion` (generated like off-core's `OffCoreVersion`; both modules share the project
  version, no resource read at runtime).
- **Plug-in (AC-18).** Behaviour of the PROJ-7 test plug-in (AC-27), bound to Appendix A's
  `https://defs.example.org/off/attribute-completeness/1.0` with digest
  `sha-256:9e2efca934af8ac63cd33de17381b3641b0ef24031fb6eeb06e216d3099e282d` (the §7.3 example).
  A missing detail member is `INVALID_VALUE` instead of an exception.
- **Output (AC-6, AC-21).** `Jcs.write` of the JSON tree. `--pretty` re-indents the JCS text (two
  spaces, `": "`), so member order and escaping stay JCS. No locale, clock or platform input.
- **No local path in a result (AC-10, AC-21).** The evaluator gets a wrapper around the PROJ-5
  `LocalDirectoryResolver`: a "missing" answer carries a fixed reason without a path ("not in the
  case's artifact index", or "listed … but its file cannot be read from the case directory"), so
  an error decision (EC-4, missing policy) has the same bytes wherever the case lies. Diagnostics
  on stderr keep the detailed message.
- **Result file (AC-4).** The result is written through a stream; only a file the run has opened
  (and so truncated) is removed after a failure. An existing `--out` that cannot be opened stays.
- **Coverage (AC-22).** The adapter POM sets `coverage.line.minimum` 0.80 and
  `coverage.branch.minimum` 0.70.

## D) Dependencies
- `info.picocli:picocli` (version already in the parent POM) — runtime of the adapter only.
- `maven-shade-plugin` (new plugin version property in the parent POM) — build only.
- Test: JUnit, AssertJ, Nimbus JOSE+JWT (independent check of the `sign` result).

## E) Tests
- Sample cases under `src/test/resources/cases/` (AC-20): Appendix A evaluate (decision with A.5
  outcomes, FIT), verify valid / tampered / `alg: none`, validate valid / invalid profile and a
  credential as `FitnessReport`, sign (checked with Nimbus and `ReportVerifier`), plus error
  cases for exit 2. The Appendix A report JWS is the deterministic (RFC 6979) JWS of PROJ-12,
  copied once; its digest equals the vendored `artifacts.json`.
- In-process tests via `Main.run(args, err)` for exit codes, stdout stays empty (checked by
  capturing `System.out`), byte-identical repeated runs under other default locale / time zone.
- One test runs the shaded JAR via the launcher script in a child process (`java -jar`) after
  `package` (integration test bound to `verify`).
