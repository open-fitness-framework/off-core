# PROJ-19: Caller-Stated Evidence Set

**Status:** Planned
**Created:** 2026-12-10

Source: the OFF Evaluator's request building through OFC discovery (off-evaluator PROJ-11, [off-evaluator#45](https://github.com/open-fitness-framework/off-evaluator/pull/45)). The OVA searches the OFF Catalogue for every report on an asset, pins them in an evaluation request and evaluates it with off-core. OFF 0.3 §10.5 and §11 do not allow a decision to suggest a more complete search than was done, and off-core 0.2.0 always opens `limitations` with "Submitted-only evidence set; no discovery was performed.", which is false for such a request.

## Dependencies
- PROJ-18 (memory per verified report, combined call): built and merged first. This feature adds the statement to PROJ-18's combined call; PROJ-18's spec stays as it is.
- PROJ-10 (steps 6–8, `Evaluator`, `limitations`): this feature changes its code. PROJ-10 AC-6 and AC-24 hold unchanged for a call without a statement; with a statement, the first line is replaced (AC-1, AC-3).
- PROJ-9 (steps 1–5): its evaluation errors become error decisions that carry the statement (AC-3); PROJ-9 itself is not changed.
- PROJ-11 (`Preflight.check`) and PROJ-13 (conformance adapter): not changed; their decisions keep the submitted-only line (AC-11).
- PROJ-12, PROJ-13 and the pinned `off-conformance` run: their expected outputs prove that decisions without a statement do not change (AC-9).

## Terms
- **Statement**: the evidence-set statement a caller passes with an evaluation: one line of text that says how the request's `reportResources` were gathered. off-core does not interpret it.
- **Valid statement**: a string that is not empty, has at least one character without the Unicode property White_Space, and contains no line terminator (U+000A, U+000D, U+0085, U+2028, U+2029), no other control character (Unicode general category Cc, e.g. U+0000, U+0009) and no lone surrogate.
- **Combined call**: PROJ-18's call on `Evaluator` that returns the decision and the inventory of one run.
- **Without a statement**: `Evaluator.evaluate(requestRef, decisionId, decidedAt)` as in 0.2.0, or the combined call without a statement. How a call passes the statement (overload, added call, type) is the factory's choice, within AC-10: the existing calls keep their signatures, so a call without a statement is the existing call.

## User Stories
- As a developer of the OVA I want to pass a line that describes my catalogue search with the evaluation, so that the decision states the evidence set that was actually searched and never says "no discovery was performed" for a request built from discovery.
- As a developer of the OVA I want the statement in error decisions too, so that a search stopped after 10,000 reports is stated in the `RESOURCE_LIMIT` decision.
- As a developer of any OFF tool that discovers evidence I want the decision to come whole from off-core, so that I do not rewrite off-core's `limitations` afterwards and depend on their wording and position.
- As an existing caller of `Evaluator.evaluate` I want every decision without a statement to stay byte-identical to 0.2.0, so that nothing changes for me.
- As an auditor I want the result, the traces and every other line of a decision to be independent of the statement, so that the statement only describes the evidence set and never changes the outcome.

## Out of Scope
- The wording of statements. off-core does not prescribe, interpret or check their content beyond the rules of a valid statement, and offers no helper that builds a statement from search parameters (catalogue, `assetId`, search time).
- Replacing or suppressing the second fixed line ("No revocation channel was checked.") or any other line, and adding further caller lines to `limitations`.
- Changing the wording of the other lines, including "<N> submitted report(s) contained no record for any requirement." and the duplicate lines.
- Recording the statement in the evaluation request, in another decision member or in a machine-readable form (that would need a change of the OFF specification).
- A statement for `Preflight.check` or the conformance adapter.
- Any change of `EvaluationPreparation.prepare` or the inventory.
- A length limit on the statement.
- Releasing 0.3.0 (PROJ-14 flow), and the OVA's move to that release (off-evaluator PROJ-11).

## Acceptance Criteria

### Statement in the decision
- [ ] AC-1: Given an evaluator, a pinned request and a valid statement, when `Evaluator.evaluate` is called with `requestRef`, `decisionId`, `decidedAt` and the statement, then `limitations` starts with the statement exactly as given (same characters, no trimming, no normalization), followed by "No revocation channel was checked." and then by the same lines as without a statement, in the same order.
- [ ] AC-2: Given the same arguments with and without a valid statement, then the two decisions are equal in every member except the first line of `limitations`: `id`, `request`, `evaluator`, `decidedAt`, `evaluationStatus`, `result`, `requirementResults`, `errors` and every other `limitations` line. This is checked for the decisions of the PROJ-12 specification examples and for at least one decision of each kind: `FIT`, `NOT_FIT`, `NOT_ASSESSABLE`, a completed decision with an unsatisfiable-constraint line, a duplicate line and the no-record line, and each error decision of AC-3.
- [ ] AC-3: Given a valid statement, when the evaluation ends in an error decision (request not found or with another digest: `INVALID_REQUEST`; request over the artifact limit: `RESOURCE_LIMIT`; any evaluation error of steps 1–5, e.g. more than 10,000 `reportResources`: `RESOURCE_LIMIT`), then `limitations` is exactly the statement followed by "No revocation channel was checked.".
- [ ] AC-4: Given the same request, arguments and statement, then repeated evaluations and every order of `reportResources` give byte-identical decisions (JCS), as PROJ-10 requires without a statement.

### Combined call
- [ ] AC-5: Given PROJ-18's combined call with a valid statement, then its decision equals (JCS) the decision of `Evaluator.evaluate` with the same arguments and statement, and for a completed decision its inventory equals the inventory of the same call without a statement.
- [ ] AC-6: Given a combined call with a valid statement that ends in an error decision, then the result holds that decision (AC-3) and no inventory, as PROJ-18 AC-5 requires.

### Invalid statement
- [ ] AC-7: Given a statement that is empty, consists only of characters with the Unicode property White_Space, or contains a line terminator (U+000A, U+000D, U+0085, U+2028, U+2029), another control character (Unicode general category Cc) or a lone surrogate, when `Evaluator.evaluate` or the combined call is called with it, then it throws `IllegalArgumentException` before the resolver is called. The message names the broken rule and, except for an empty or whitespace-only statement, the index of the first offending character (UTF-16 code units, counted from 0). Each rule is tested with the offending character at the start, in the middle and at the end of a statement.
- [ ] AC-8: Given a valid statement with leading or trailing spaces, with U+00A0 inside, with letters outside ASCII, with a character outside the Basic Multilingual Plane (a surrogate pair) or with 100,000 characters, when an evaluation runs with it, then it is accepted and appears in `limitations` exactly as given; the decision's JCS bytes hold it as UTF-8.

### Unchanged behaviour
- [ ] AC-9: Given a call without a statement, then every decision is byte-identical (JCS) to the decision of off-core 0.2.0 (and, for the combined call, to PROJ-18). The tests of PROJ-10, PROJ-11, PROJ-12, PROJ-13 and PROJ-18 pass without a change to any expected decision, and the pinned `off-conformance` run (`.github/workflows/conformance.yml`) passes. The pull request's Conformance workflow checks the pinned run; the factory does not set it up or run it locally.
- [ ] AC-10: Given `Evaluator.evaluate(ArtifactRef, String, Instant)`, PROJ-18's combined call `Evaluator.evaluateWithInventory(ArtifactRef, String, Instant)` with its result type `EvaluationResult`, `Evaluator.SUBMITTED_ONLY` and `Evaluator.NO_REVOCATION`, then their signatures, values and behaviour are unchanged, and so are the members of `EvaluationResult`; the statement comes through an overload or an added call, never through a changed signature; the other argument checks of the calls (`decisionId`, `decidedAt`, `decidedAt` before `evaluatedAt`, resolver I/O error) throw as before, with or without a statement.
- [ ] AC-11: Given `Preflight.check` and the conformance adapter's `evaluate` command, then they offer no statement, and their decisions start with "Submitted-only evidence set; no discovery was performed." as in 0.2.0.

### Documentation and gates
- [ ] AC-12: Given the Javadoc of `Evaluator` (the class, where it describes `limitations`, and every call that takes a statement), then it describes the statement: that it replaces the first fixed line in completed and error decisions, the rules of a valid statement and the exception, that off-core writes it verbatim without interpreting it, and that the caller is responsible for it not suggesting a more complete search than was done (OFF 0.3 §10.5, §11).
- [ ] AC-13: Given `CHANGELOG.md`, then `[Unreleased]` lists under "Added" the optional evidence-set statement of `Evaluator.evaluate` and the combined call, and states that decisions without it are unchanged.
- [ ] AC-14: Given `./mvnw -B verify`, then all gates pass: format, Error Prone and NullAway, tests, coverage of at least 90 % lines and 85 % branches in `off-core`, javadoc.

## Edge Cases
- EC-1: The statement equals "Submitted-only evidence set; no discovery was performed." → the decision is byte-identical to the one without a statement.
- EC-2: The statement equals "No revocation channel was checked." → that line appears twice; off-core neither removes duplicates nor interprets the statement.
- EC-3: Leading or trailing spaces → kept as given; only a statement made only of whitespace is rejected (AC-8, AC-7).
- EC-4: A tab inside the statement → rejected as a control character (AC-7).
- EC-5: An invalid statement for a request that does not exist → `IllegalArgumentException`, no error decision, the resolver is not called.
- EC-6: An invalid statement together with an invalid `decisionId` or `decidedAt` → `IllegalArgumentException`; which of the problems the message names is not specified.
- EC-7: A valid statement and `decidedAt` before the request's `evaluatedAt` → `IllegalArgumentException` as in 0.2.0 (PROJ-10).
- EC-8: Empty `reportResources` with a statement → a completed decision as without a statement (e.g. `NOT_ASSESSABLE`); `limitations` starts with the statement and "No revocation channel was checked.".
- EC-9: Several evaluations on one `Evaluator` at the same time with different statements → each decision carries its own statement; the evaluator stays immutable and thread-safe if the resolver is.

## Load and limits
- Not relevant: one string per evaluation, written once into the decision. No new limit, no measurable memory or run-time effect beyond the string's own size; there is no length limit (Product Decisions).

## Technical Constraints
- None.

## Open Questions
- [ ] None.

## Product Decisions
- **A spec of its own, not an amendment of PROJ-18** (2026-12-10): PROJ-18 is about memory and is already with the factory; both features are meant to be in 0.3.0, so the OVA moves to a new off-core version once.
  - Rejected: amending PROJ-18, because it would mix two concerns in one handed-over spec.
- **The caller supplies the text; off-core neither builds nor dates it** (2026-12-10): the evaluation stays deterministic (no clock), and the line holds facts only the caller knows (the catalogue, the `assetId`, the search time). The decision still comes whole from off-core.
  - Rejected: the OVA replacing off-core's first line itself, because the OVA would depend on the wording and position of off-core's fixed lines (decided in off-evaluator PROJ-11).
- **The statement applies to every decision of the call, error decisions included** (2026-12-10): a built request that ends in an error is still a discovered evidence set, and the OVA states a search stopped after 10,000 reports in a `RESOURCE_LIMIT` error decision.
  - Rejected: completed decisions only, because error decisions of built requests would keep a false line.
- **Strict rules, verbatim text, no length limit** (2026-12-10): a statement is one line; empty or whitespace-only text, every line terminator, every other control character and lone surrogates are rejected; everything else is written exactly as given. Loosening the rules later is easy, tightening them breaks callers.
  - Rejected: rejecting only empty text, CR and LF, because U+2028, tabs and lone surrogates would pass, and a lone surrogate would fail only later, when the decision is written as JCS.
  - Rejected: a length limit (e.g. 2,000 characters), because the caller is the application itself and the OVA's line stays far below any useful limit.
- **An invalid statement throws `IllegalArgumentException` before anything is resolved** (2026-12-10): it is a caller error, like an invalid `decisionId` or `decidedAt`.
  - Rejected: an error decision, because no OFF code fits (the request is fine, the caller is wrong) and its `limitations` would need a valid statement itself.
- **Only the first line changes** (2026-12-10): the second fixed line and every other line keep their wording, "submitted report(s)" included, because the reports are the request's `reportResources` however they were gathered, and the OVA relies on a request posted again giving the same decision except the first line (off-evaluator PROJ-11 AC-25).
- **`Preflight.check` and the conformance adapter stay unchanged** (2026-12-10): a producer checks the reports it hands in itself, and the adapter runs submitted cases, so "submitted-only" is true for both.
  - Rejected: a statement for `Preflight.check`, because there is no caller for it and it would change one more public API.
- **Built after PROJ-18** (2026-12-10): both features change `Evaluator`; built in this order, PROJ-19 adds the statement to an existing combined call and the two pull requests do not overlap.
- **The combined call keeps its signature** (2026-12-10): PROJ-20 is built at the same time as this feature and calls PROJ-18's combined call in its measurement code. With the signature unchanged, both pull requests compile in either merge order.
  - Rejected: an added parameter on the combined call, because the pull request merged second would no longer compile.
  - Rejected: building them independently, because PROJ-18's spec would need an amendment if PROJ-19 came first.
- **The factory leaves the pinned conformance run to the pull request's workflow** (2026-12-10): as in PROJ-18; it needs a download of the suite, a token and uv, and the workflow runs it on every pull request.
- **No change of the OFF specification** (2026-12-10): §11 names "a submitted-only evidence set" as an example of a material bound and prescribes no wording; a discovered evidence set stated in free text fits it.
- **Version** (2026-12-10): no version change here; PROJ-18 sets the development version to `0.3.0-SNAPSHOT`. The release stays with PROJ-14; the OVA moves to it in off-evaluator PROJ-11.

## Accepted cost drivers
- None. The feature adds one optional string to two calls; the largest criteria (AC-2 and AC-9, equal decisions across the existing test cases) reuse the existing fixtures and expected decisions.
