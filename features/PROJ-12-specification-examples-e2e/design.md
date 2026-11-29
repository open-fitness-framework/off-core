# Design: PROJ-12 Specification Examples and Guides as End-to-End Tests

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core/src/test/resources/spec-examples/      vendored copy (test resources only)
+-- SOURCE.properties                          repository, full commit SHA, path, date of the copy (AC-2)
+-- .gitattributes                             "* -text": digests cover the exact bytes
+-- .gitignore                                 "*.jwt": signed reports are never committed
+-- appendix-a/                                byte-for-byte copies of off-specification
+-- inspire-road-network/                      spec/0.3/examples/<name>/ incl. src/manifest.json
+-- tree-vitality-orthoimagery/                and src/keys/TEST-ONLY-*, without *.jwt (AC-1)
+-- clinical-trial-submission/

scripts/sync-spec-examples                     run by a person only: replaces the copy with the
                                               examples of a given off-specification commit (AC-3)

off-core/src/test/java/.../core/examples/       new test package (public API only, no .internal)
+-- SpecExamples        discovery of the example folders (every folder with src/manifest.json),
|                       the SOURCE record, display labels (example + guide section)
+-- SpecExample         one example: manifest, artifacts.json, OFF objects, generated JWS (cached),
|                       resolver, key lookup, supported definitions, expected decisions
+-- Rfc6979             deterministic ES256 over JCS with BouncyCastle (test scope, AC-5)
+-- JsonDiff            first differing JSON Pointer between two JSON trees (AC-14)
+-- VendoredCopyTest    AC-1, AC-2, AC-4, AC-16
+-- GeneratedReportsTest AC-5, AC-6 (+ RFC 6979 known-answer vector)
+-- ExampleObjectsTest  AC-8
+-- ExampleReportsTest  AC-9
+-- ExampleDecisionsTest AC-10 – AC-14
+-- TestScopeTest       AC-7, AC-15 (BouncyCastle only in test scope, no clock/network in these tests)
```
The §7.3 test plug-in of PROJ-7 (`HeightCompletenessPlugin`, test code) becomes `public` so the
new package can use it; its behaviour is unchanged.

**Main code change (revised PROJ-15 AC-18 / EC-5, answer in #59):** the bounds of a definition's
`range` are strings in the representation of `valueType` (`"range": {"minimum": "0"}`), as §7.1 and
every example write them, not typed value objects. `ValueRange` holds the two bound strings; the
definition reader checks each bound as a string (`WRONG_JSON_TYPE`) with the grammar of `valueType`
(`INVALID_DECIMAL` / `INVALID_INTEGER_STRING`), then `INVALID_RANGE`; read on its own, a bound must
be a decimal string (integer strings are decimal strings). The writer writes the strings. The PROJ-7
range check builds typed values from the bounds with the definition's `valueType` and `unit`, so
`OUT_OF_RANGE` is unchanged. `TypedValues` gains two small public helpers (value grammar check,
exact numeric comparison of two value strings).

## B) Data model
Nothing is stored. The tests read the vendored files, keep the generated JWS in memory (one cache
per example, built once per test run) and compare JSON trees. The JWS never touch the disk.

## C) Technical decisions
- **Driven by the manifest (EC-2, EC-4).** Reports are the `src/manifest.json` entries with `sign`;
  for each, the committed `credentialOutput` file is parsed strictly (PROJ-3), written as JCS
  (PROJ-5), signed with the named TEST ONLY key and `kid`. Expected decisions are the entries with
  `index: false`. A new report or a new guide is picked up after a sync without code changes.
- **RFC 6979.** BouncyCastle's low-level `ECDSASigner` with the HMAC-DRBG k calculator over the
  SHA-256 of the signing input, R‖S as 64 bytes. No JCA provider is registered (no global state).
  A known-answer test with the RFC 6979 A.2.5 vector (P-256, SHA-256, "sample") proves the signer
  independently of the examples.
- **Out of sync first (AC-6).** Preparing an example generates every JWS and compares its SHA-256
  with the `artifacts.json` digest; a mismatch fails with "example <name> out of sync: <report>"
  before any verification or evaluation of that example runs.
- **Resolver (AC-10).** A small test resolver tries PROJ-5 `LocalDirectoryResolver` over the
  example folder (reads the real `artifacts.json`) first and then an `InMemoryResolver` with the
  generated JWS (and, for AC-13, the reordered request). JWS paths are missing on disk, so the
  in-memory fallback serves them.
- **Evaluator configuration (AC-10).** Authorized policy: the request's `trustPolicy`. Supported
  definitions: every `definitions/*` artifact of the index, "generic only"; for Appendix A
  `attribute-completeness` with the §7.3 plug-in. Default limits. `evaluate(expected.request,
  expected.id, expected.decidedAt)` with the identity `expected.evaluator`. Every request of the
  index must be referenced by exactly one expected decision.
- **Comparison (AC-10, AC-11, AC-14).** Both decisions are written as JCS and read back as trees
  (so number spelling cannot differ), `limitations` removed for the guides, then `JsonDiff` finds the
  first differing pointer; the failure message names example, request and pointer. For guides the
  number of `limitations` lines is compared. Display names come from a small label table
  ("INSPIRE guide §7: decision for snapshot 1"); an unknown future example falls back to
  "<folder>: decision for <request file>".
- **Extension examples (AC-8, AC-9, AC-12).** An example is an extension example when one of its
  requests declares a non-empty `requiredExtensions`. Then every object except the assertion
  definitions must yield at least one violation, all `UNSUPPORTED_EXTENSION`; definitions must
  read cleanly and round-trip. Each JWS's signature is checked with the key the policy pins (lookup
  built from the policy's `trustedIssuers` via `TrustedIssuer.read` + `InMemoryKeyLookup`, because
  the policy itself is rejected), and `ReportVerifier` must return only `UNSUPPORTED_EXTENSION`
  (a key or signature problem would add `UNKNOWN_KEY`/`INVALID_SIGNATURE`). Evaluation: `result`
  null, errors all `UNSUPPORTED_EXTENSION`, one per declared extension. Other codes fail the test.
- **Reverse order (AC-13).** The request tree with `reportResources` reversed is written as JCS and
  added to the resolver under the same `id` (other digest); its decision's JCS without `request`
  must equal the first decision's JCS without `request`.
- **Sync script (AC-3, EC-1).** Bash; clones the given repository (default GitHub, a local path is
  allowed) into a temp folder, checks out the SHA, fails if `spec/0.3/examples/` is missing, copies
  every example folder with `src/manifest.json` (without `*.jwt`) into a staging folder and only
  then swaps it with the copy and rewrites `SOURCE.properties`. The Maven build never calls it.
- **AC-7 / AC-15.** A test checks that the `bcprov` dependency of `off-core` has test scope and that
  neither main sources nor the adapter mention BouncyCastle; a scan of the new test sources rejects
  clock and network APIs.

## D) Dependencies
- `org.bouncycastle:bcprov-jdk18on` 1.87, test scope only, version property in the parent POM
  (RFC 6979 deterministic ECDSA, which the JDK does not offer).

## E) Backend needed?
No. Library tests only.

## Decision Log
| Decision | Alternative | Trade-off |
|---|---|---|
| Composite resolver (directory index + in-memory JWS) | Everything in memory | The directory resolver also exercises PROJ-5's index reading end to end. |
| Extension example detected from the requests' `requiredExtensions` | Hard-coded folder name | Works for future guides (EC-4); clinical trial is detected automatically. |
| Low-level BouncyCastle signer | BC JCA provider | No provider registration, no global state; same RFC 6979 result. |
| `ValueRange` holds bound strings | Keep typed values and synthesize type/unit on reading | The model mirrors the JSON form; round trip is byte-exact without hidden data. |
| Generated JWS cached per example | Generate per test | Fewer signatures, same bytes (deterministic). |
