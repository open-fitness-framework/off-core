# QA-Bericht: PROJ-12 Specification Examples and Guides as End-to-End Tests (#59)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Getestet am:** 2026-11-29 · **Commit:** `0fb952f` (plus this report)

## Ergebnis
**Produktionsreif:** Ja
- Akzeptanzkriterien: 16 von 16 bestanden, Edge Cases 5 von 5
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0
- Main code change, as approved in #59: definition `range` bounds are value strings (revised PROJ-15 AC-18 / EC-5). The examples use this form, and the old reader rejected all 12 range definitions with `WRONG_JSON_TYPE`.

## Akzeptanzkriterien
- ✅ AC-1: the four example folders are copied byte for byte from off-specification@6caf96d, with `src/manifest.json` and the TEST ONLY keys and without any `*.jwt` (VendoredCopyTest). A manual re-sync from the pinned commit gave no diff.
- ✅ AC-2: `SOURCE.properties` records the repository, the full SHA and the date.
- ✅ AC-3: `scripts/sync-spec-examples <sha> [repo]` replaced the copy with the 4 examples of 6caf96d (no diff, run by hand with a local clone). Maven never calls it.
- ✅ AC-4: every committed artifact listed in `artifacts.json` exists with its stated digest (45 checks).
- ✅ AC-5: all 14 report JWS are generated from `*.credential.json` with RFC 6979 (BouncyCastle low-level signer). The RFC 6979 A.2.5 known-answer vector passes.
- ✅ AC-6: all 14 generated JWS match their pinned digests. A changed credential fails with "example <name> out of sync: <report>" before any evaluation.
- ✅ AC-7: `bcprov` has test scope. Neither the main code nor the adapter mentions BouncyCastle (TestScopeTest).
- ✅ AC-8: every object of Appendix A, INSPIRE and tree vitality reads without violation and round-trips. This now includes all range definitions. In the clinical trial, every extension object gives only `UNSUPPORTED_EXTENSION`, and its definition reads cleanly and round-trips.
- ✅ AC-9: every JWS verifies with the policy's key lookup, and the credential equals the committed one. Clinical trial: the signature verifies with the pinned key, then the report is rejected with `UNSUPPORTED_EXTENSION` only.
- ✅ AC-10: all documented decisions match (Appendix A 1, INSPIRE 2, tree vitality 3). The comparison covers every member except `limitations`.
- ✅ AC-11: Appendix A matches including `limitations`. For the guides, the number of limitation lines matches.
- ✅ AC-12: both clinical trial requests give `result` null and only `UNSUPPORTED_EXTENSION` errors, one per declared extension.
- ✅ AC-13: with `reportResources` reversed, every decision gives identical JCS except `request`.
- ✅ AC-14: a failing comparison names the example, the request and the first differing pointer, and the display names give the guide section (test `failureMessage`).
- ✅ AC-15: no clock or network APIs are used in the example tests (scan). The tests are part of `./mvnw -B verify`, which is green with the coverage gates.
- ✅ AC-16: source commit 6caf96d contains all four examples.

## Edge Cases
- ✅ EC-1: run with a commit that has no `spec/0.3/examples/`, the script fails ("the copy is unchanged") and leaves the copy untouched (checked by hand).
- ✅ EC-2: reports and expected decisions come from `src/manifest.json`, not from code.
- ✅ EC-3: no test was relaxed. The range mismatch was reported in #59 and resolved in the spec (PROJ-15 revision).
- ✅ EC-4: examples are found from their `src/manifest.json`, and extension examples are detected from `requiredExtensions`.
- ✅ EC-5: the clinical-trial RA2 (with `corrects`) verifies its signature and is rejected with `UNSUPPORTED_EXTENSION` only.

## Regression (PROJ-15 / PROJ-7 range change)
- Range tests rewritten for revised AC-18 / EC-5:
  - a typed value object or a non-string bound gives `WRONG_JSON_TYPE`
  - a bad grammar gives `INVALID_DECIMAL` / `INVALID_INTEGER_STRING`
  - `INVALID_RANGE` uses exact comparison
  - `DEFINITION_FORM_MISMATCH` for non-numeric types is unchanged
- PROJ-7 `OUT_OF_RANGE` tests (including the EC-5 "0.980" vs "0.98" case) are green, with fixtures in the new form.
- New unit tests for `TypedValues.isValidValue` and `TypedValues.compareNumericValues`.

## Sicherheit
- Keine Auffälligkeiten. Only test-scope code was added, plus a stricter reader rule. The keys are the public TEST ONLY keys of the specification, and no JWS is committed.

## Automatisierte Tests
- `./mvnw -B verify`: 1441 tests in off-core plus the adapter, green. This includes format, Error Prone + NullAway, coverage and javadoc.
