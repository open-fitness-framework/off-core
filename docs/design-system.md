# Design System: API and Output Guide

> Decided with `/init` on 2026-11-28. off-core has no UI. Its "design" is the Java API that implementers use and the output of the conformance adapter. The factory follows this guide for every public type and every CLI change.

## Principles

1. **Strict and explicit.** Every rule of the specification is enforced, and every rejection is reported with a code and a location. Nothing is fixed up silently.
2. **Same input, same bytes.** Deterministic output, independent of order, clock, locale or platform.
3. **The specification is the vocabulary.** Type, field and code names are the specification's names. No synonyms, no abbreviations of our own.
4. **Small surface.** Only what implementers need is public. Everything else is in `.internal` packages and not exported by the module.

## Model types

- Java `record`s, immutable. Collections are copied with `List.copyOf` / `Map.copyOf`, and `null` is not allowed inside collections.
- Optional fields are `@Nullable` (JSpecify) in the record and documented as optional. No `Optional` in record components; accessor helpers may return `Optional`.
- Types with more than about four fields get a builder: `FitnessProfile.builder()…build()`. `build()` returns `Validation<T>`, never an invalid object.
- Typed values use `BigDecimal` / `BigInteger` and keep their original string form for output.
- Timestamps are `Instant` and are serialised in the UTC format of §4.2.

## Errors and results

| Situation | Behaviour |
|---|---|
| Parsing or validating input | Return `Validation<T>`: either the value, or **all** `Violation`s found |
| Evaluating | Never throws because of inputs. Problems become `errors` (with `result: null`), excluded reports with reason codes, and `limitations` in the `FitnessDecision` (§11) |
| Resolver I/O failure | Unchecked `OffException` (I/O only) |
| Programming error (null argument, misconfiguration) | `NullPointerException` / `IllegalArgumentException` / `IllegalStateException` with a clear message |

A `Violation` has:
- `code`: the specification's reason code where the specification defines one, otherwise a documented off-core code in `UPPER_SNAKE_CASE`, listed in one `ViolationCode` enum;
- `pointer`: a JSON Pointer (RFC 6901) to the offending member, `""` for the document;
- `message`: English text for humans. Tests never assert on it, they assert on `code` and `pointer`.

The order of violations is deterministic: document order, then code.

## Naming

- Types: specification names in PascalCase (`FitnessProfile`, `TrustPolicy`, `EvaluationRequest`, `FitnessDecision`, `ArtifactRef`).
- Members: specification member names in camelCase as in the JSON (`specVersion`, `evaluatedAt`, `reasonCode`).
- Entry points are verbs on small façades: `OffJson.parse…`, `OffJson.write…`, `ReportSigner.sign`, `ReportVerifier.verify`, `Evaluator.evaluate`.
- SPIs end in the role they play: `Signer`, `ArtifactResolver`, `DefinitionPlugin`.

## Documentation

- Every public type and method has Javadoc that states its contract and links the specification section (`@see` with the section number, e.g. "OFF 0.3 §8.1").
- Every reason code a method can produce is listed in its Javadoc.
- `package-info.java` in every package explains what the package is for and which spec sections it covers.
- The README shows a minimal end-to-end example: parse a request, resolve, evaluate, print the decision.

## Conformance adapter CLI

Follows the adapter protocol of the `off-conformance` briefing (§4.4); the case layout and result formats off-core reads and writes are proposed in [off-conformance#3](https://github.com/open-fitness-framework/off-conformance/issues/3). Details in PROJ-13.

- Non-interactive. Commands: `evaluate|verify|validate|sign --case <dir> --out <file>` and `info --out <file>`.
- **Result:** written only to the `--out` file, as JCS JSON (one document, no trailing newline); `sign` writes the JWS bytes. `--pretty` gives indented JSON for humans; it is never used for comparison.
- **stdout:** empty. **stderr:** diagnostics and logs, never parsed.
- **Exit codes:**
  - `0` a result was written (also when the result is a rejection or an evaluation error);
  - `2` usage error or invalid case content (harness failure);
  - `3` internal error (harness failure).
- `info` reports the off-core version, the specification version (`0.3-draft`), the adapter protocol version it implements (`protocolVersion`, currently 1, see [off-conformance `docs/adapter-protocol.md`](https://github.com/open-fitness-framework/off-conformance/blob/main/docs/adapter-protocol.md)), the conformance classes, the definitions supported with a plug-in, `genericSupport` and the supported extensions (none).
- Artifacts are resolved only through the case's artifact index (`artifacts.json`, local-directory resolver), never from the network.
