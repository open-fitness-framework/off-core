# QA Report: PROJ-19 Caller-Stated Evidence Set (#101)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-12-10 · Java 21 (OpenJDK 21.0.13; Java 25 runs in the CI matrix)

## Result
**Production-ready:** Yes
- Acceptance criteria: 14 of 14 passed (AC-9's pinned `off-conformance` run is checked by the pull request's Conformance workflow, not locally, as the spec decides)
- Edge cases: 9 of 9 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 (one gate finding fixed during the build, see "Findings")
- `./mvnw -B verify` green in about 2 min: 1,575 unit tests in off-core (119 new), 2 memory-gate tests, 124 + 4 tests in the adapter; coverage of off-core 98.8 % lines / 94.6 % branches (gates 90 / 85), `Evaluator` and `EvidenceSetStatement` fully covered; Spotless, Error Prone + NullAway, `-Werror` and javadoc pass.

## Acceptance Criteria
- ✅ AC-1: for FIT, NOT_FIT and NOT_ASSESSABLE decisions, `limitations` starts with the statement, then "No revocation channel was checked.", then the same lines in the same order (`EvidenceSetStatementTest.completedDecision`).
- ✅ AC-2: every member except the first `limitations` line is equal, and putting the submitted-only line back gives the JCS bytes of the decision without a statement. Checked for every request of every PROJ-12 specification example (`ExampleStatementTest`), for FIT, NOT_FIT, a NOT_ASSESSABLE decision with an unsatisfiable-constraint line, a duplicate line and the no-record line (`kindsCovered`), and for every error decision of AC-3.
- ✅ AC-3: request not found and digest mismatch (`INVALID_REQUEST`), request over the artifact limit and 10,001 `reportResources` (`RESOURCE_LIMIT`), profile and policy missing, and an unreadable request: `limitations` is exactly the statement and the revocation line (`errorDecision`, `errorCodes`).
- ✅ AC-4: repeated evaluations give the same JCS bytes; the reversed order and 10 shuffled orders of `reportResources` give the same JCS text apart from the request digest, for `evaluate` and the combined call (`deterministic`).
- ✅ AC-5: the combined call with a statement gives the JCS bytes of `evaluate` with it and the inventory of the call without it, for every completed kind and every PROJ-12 example (`combinedCompleted`, `ExampleStatementTest`).
- ✅ AC-6: every error kind through the combined call: the error decision with the statement, `inventory()` empty (`combinedError`).
- ✅ AC-7: each of U+000A, U+000D, U+0085, U+2028, U+2029 (line terminator), U+0000, U+0009, U+000B, U+000C, U+001F, U+007F, U+009F (control character) and lone U+D800, U+DBFF, U+DC00, U+DFFF (lone surrogate) at the start, in the middle and at the end, plus a lone surrogate after a valid pair and a reversed pair: `IllegalArgumentException` naming the rule and the index, for both calls, with a resolver that records zero calls (`invalidCharacter`, 102 cases). Empty and ten whitespace-only statements (including U+00A0, U+1680, U+2000–U+200A, U+202F, U+205F, U+3000): the rule without an index (`empty`, `whiteSpaceOnly`).
- ✅ AC-8: leading and trailing spaces, U+00A0 inside, letters outside ASCII, surrogate pairs and a 100,000-character statement are written exactly as given; the JCS text holds them as UTF-8 and reads back to an equal decision; a statement with `"` and `\` reads back unchanged (`validEdge`, `escapedCharacters`).
- ✅ AC-9: no existing test or expected decision changed (`git diff origin/main -- '*Test.java' 'src/test/resources'` shows only the two new test classes); all PROJ-10, -11, -12, -13 and -18 tests pass. The pinned conformance run is left to the PR's Conformance workflow.
- ✅ AC-10: reflection confirms the three-argument `evaluate` and `evaluateWithInventory`, their return types, the two constants (values, `public static final`) and the public members of `EvaluationResult`; the statement comes through two four-argument overloads. With a statement, null arguments, a relative `decisionId`, a fractional `decidedAt`, `decidedAt` before `evaluatedAt` and a resolver I/O error throw as before (`signatures`, `otherArgumentChecks`).
- ✅ AC-11: `Preflight` and the conformance adapter are not changed; their existing tests still expect the submitted-only line (`PreflightTest`, adapter `evaluate-appendix-a.json`).
- ✅ AC-12: the class Javadoc of `Evaluator` (the `limitations` paragraph and a paragraph "Evidence-set statement") and both overloads describe the replacement in completed and error decisions, the rules, the exception, verbatim writing and the caller's responsibility (§10.5, §11).
- ✅ AC-13: `CHANGELOG.md` `[Unreleased]` → "Added" lists the statement for both calls and states that decisions without it are unchanged.
- ✅ AC-14: `./mvnw -B verify` green (see above).

## Edge Cases
- ✅ EC-1: the statement equal to the submitted-only line gives byte-identical decisions for all nine kinds (`submittedOnlyStatement`).
- ✅ EC-2: the statement equal to the revocation line appears twice, completed and error (`revocationStatement`).
- ✅ EC-3: leading and trailing spaces kept (`validEdge`).
- ✅ EC-4: a tab at start, middle and end is rejected as a control character (`invalidCharacter`).
- ✅ EC-5: invalid statements are rejected for a request that the resolver does not hold, and the resolver is not called (`invalidCharacter`, `empty`, `whiteSpaceOnly`).
- ✅ EC-6: invalid statement with a relative `decisionId` or a fractional `decidedAt` → `IllegalArgumentException` (`invalidStatementAndArguments`).
- ✅ EC-7: valid statement and `decidedAt` before `evaluatedAt` → `IllegalArgumentException` (`otherArgumentChecks`).
- ✅ EC-8: empty `reportResources` with a statement → completed `NOT_ASSESSABLE`, starting with the statement and the revocation line (`emptyReportResources`).
- ✅ EC-9: 32 concurrent calls (both kinds) on one evaluator with 32 different statements each carry their own statement and are otherwise byte-identical (`concurrent`).

## Measured Limits
- No criterion states a limit. The statement check is one pass over the string; the 100,000-character case runs within the normal test time.

## Findings
- The project's own rule test (`InventoryTest.noNetworkFilesClockOrGlobalState`) rejected `Locale`/`String.format` in the first version of the statement check; the offending character is now named with `HexFormat`. Fixed before the final verification.

## Bugs
- None.

## Security
- No findings. The statement is caller input written into a decision; control characters, line terminators and lone surrogates are rejected, so it cannot break the line structure of `limitations` or the JCS output. No length limit, as the spec decides; the caller is the application itself.

## Automated Tests
- Unit: `EvidenceSetStatementTest` (111 tests), `ExampleStatementTest` (8 tests over the PROJ-12 examples). No E2E framework (library).
