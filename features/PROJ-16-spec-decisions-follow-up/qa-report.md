# QA-Bericht: PROJ-16 Follow-up to the Specification Decisions (#35)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Getestet am:** 2026-11-28 · **Commit:** `ede680a` (code under test; this report is committed on top)

## Ergebnis
**Produktionsreif:** Ja
- Akzeptanzkriterien: 11 von 11 bestanden
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0

## Akzeptanzkriterien
- ✅ AC-1: Report body with `"requiredExtensions": []` → `EMPTY_ARRAY` at `/requiredExtensions` (body read on its own) and at `/credentialSubject/offReport/requiredExtensions` (credential); builder `requiredExtensions(List.of())` gives the same violation, the record constructor throws (`RequiredExtensionsTest.reportBody`, `reportBuilder`; `FitnessReportTest.noExtensions`).
- ✅ AC-2: Trust policy and evaluation request with `[]` → `EMPTY_ARRAY` at `/requiredExtensions`, read and built (`RequiredExtensionsTest.trustPolicy`, `evaluationRequest`; `TrustPolicyTest.constraints`, `EvaluationRequestTest.extensions`).
- ✅ AC-3: Profile with `[]` → `EMPTY_ARRAY` as before, same code, pointer and message as AC-1/AC-2 (one shared check) (`RequiredExtensionsTest.profile`, `FitnessProfileTest.requiredExtensions`).
- ✅ AC-4: Absent `requiredExtensions` stays valid in all four objects (Appendix A.1–A.4 fixtures); non-empty declarations still give `UNSUPPORTED_EXTENSION`, `DUPLICATE_EXTENSION` (report) / `DUPLICATE_ENTRY` (others) and `INVALID_URI` — all existing tests unchanged and green.
- ✅ AC-5: A valid model can no longer hold an empty list; `toJson()` of all four objects never contains `requiredExtensions` (`RequiredExtensionsTest.absent`). The trust policy builder test no longer expects `requiredExtensions: []` to be written.
- ✅ AC-6: `grep -i "interim\|provisional"` over all Java sources finds only `Extensions` (E1–E5, §2.2 wording, out of scope). Each former note now names the section and "decided in off-specification#N" (#7 `Uris`, #8 `TypedValues`, #9 `JsonNumbers`/`Durations`, #10 readers/`UNKNOWN_MEMBER`, #11 `ResultReason`, `TestResult`, `EvidenceItem`, `MediaTypes`, `ProfileReader`, `DecisionReader`, `ReportReader`, `package-info`, `FitnessReport`).
- ✅ AC-7: `ViolationCode` documents the structural codes as mapping to `INVALID_VALUE` and `VALIDITY_ORDER` to `INVALID_TIME` per §6.3 (decided in off-specification#11); `ViolationCodeMappingTest` is unchanged apart from display names and green.
- ✅ AC-8: No test display name says "provisional"; all `RequiredExtensionsTest` display names start with `§4.1`.
- ✅ AC-9: `DecisionReader` Javadoc states that `advisory` and `statusChecks` are extension members allowed only when the request declares the extension (§11, off-specification#11) and that off-core rejects them with `UNSUPPORTED_EXTENSION`; behaviour unchanged (existing decision tests green).
- ✅ AC-10: PROJ-3, PROJ-4 and PROJ-15 specs each have one added "Superseded in part by PROJ-16 (2026-11-28): the specification issues are decided; …" line; PROJ-4 AC-34 carries a superseded note pointing to PROJ-16 AC-1. No other line changed; `design.md`/`qa-report.md` of these features untouched.
- ✅ AC-11: `./mvnw -B verify` green: Spotless, Error Prone + NullAway, 745 + 1 tests, JaCoCo coverage checks met, Javadoc.

## Edge Cases
- ✅ EC-1: Report body with `[".../extensions/E4"]` → `UNSUPPORTED_EXTENSION` at `/requiredExtensions/0` only (`RequiredExtensionsTest.nonEmpty`, also for policy, request, profile).
- ✅ EC-2: Request with `[]` and a `selection` scope → both `UNDECLARED_EXTENSION` (`/scope/kind`) and `EMPTY_ARRAY` (`/requiredExtensions`) (`RequiredExtensionsTest.emptyAndUndeclared`).
- ✅ EC-3: Builders with an explicitly empty list → `EMPTY_ARRAY` with the same pointer as reading, for report, policy, request and profile.

## Bugs
- Keine.

## Sicherheit
- Library without network, I/O or UI; the change only adds one more rejection. No new inputs, no secrets. No JSON fixture in the repo (tests, conformance adapter) contained `requiredExtensions: []`.

## Automatisierte Tests
- Unit: new `RequiredExtensionsTest` (8 tests); adjusted `FitnessReportTest` (AC-34 → PROJ-16 AC-1, immutability test now uses the evidence list), `TrustPolicyTest`, `EvaluationRequestTest`, `ViolationCodeMappingTest` (names). E2E: not applicable (library).

## Screenshots
Keine (keine sichtbare Oberfläche).
