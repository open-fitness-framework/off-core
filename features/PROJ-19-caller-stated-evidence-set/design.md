# Design: PROJ-19 Caller-Stated Evidence Set

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core, package eval
+-- Evaluator
|   +-- evaluate(requestRef, decisionId, decidedAt)                         (unchanged)
|   +-- evaluate(requestRef, decisionId, decidedAt, statement)              (new overload)
|   +-- evaluateWithInventory(requestRef, decisionId, decidedAt)            (unchanged)
|   +-- evaluateWithInventory(requestRef, decisionId, decidedAt, statement) (new overload)
|   +-- Header (internal)       now also carries the first limitations line
|   +-- error decisions         take the first line from the header
+-- EvidenceSetStatement (new, internal)  checks a statement against the rules of a valid statement
+-- DecisionSteps               completed decisions take the first line from the header

Unchanged: EvaluationResult, SUBMITTED_ONLY, NO_REVOCATION, Preflight.check,
           the conformance adapter, EvaluationPreparation, the inventory
```

## B) Data Model
Nothing is stored. The statement is one string per call. It travels with the other caller-given members of the decision (id, request, decidedAt) and is written as the first line of `limitations`, exactly as given. A call without a statement uses "Submitted-only evidence set; no discovery was performed." as the first line, as in 0.2.0.

## C) Technical Decisions
- **Overloads with a fourth argument** on `evaluate` and `evaluateWithInventory`. The existing three-argument calls keep their signature and simply pass the fixed first line, so their decisions stay byte-identical and PROJ-20 compiles in either merge order (AC-9, AC-10).
- **The statement replaces the first line at the one place it is written.** Completed decisions (steps 6–8) and error decisions (request not found, digest mismatch, artifact limit, errors of steps 1–5) all build their `limitations` from the same internal header, so the statement reaches every kind of decision through one path, and every other line and member cannot depend on it (AC-1, AC-2, AC-3, AC-5, AC-6). No post-processing of a finished decision.
- **The statement is checked first, before the resolver is touched**, in this order: empty; then one pass from the start, which reports the first character that is a line terminator (U+000A, U+000D, U+0085, U+2028, U+2029), another control character (category Cc) or a lone surrogate, with its index in UTF-16 code units; then whitespace-only. A statement of only control characters (e.g. a single tab) is therefore reported as a control character at index 0 (AC-7, EC-4, EC-5). `IllegalArgumentException` like the other caller errors; `null` gives `NullPointerException` like the other arguments.
- **White_Space as defined by Unicode**, written out as the fixed list of code points (U+0009–U+000D, U+0020, U+0085, U+00A0, U+1680, U+2000–U+200A, U+2028, U+2029, U+202F, U+205F, U+3000), not Java's `Character.isWhitespace`, which leaves out U+00A0 and adds U+001C–U+001F (AC-7, AC-8).
- **No trimming, normalization, deduplication or length limit**: the string goes into the decision as is (AC-8, EC-1, EC-2, EC-3).
- **Thread safety unchanged:** the statement is an argument of the call, not state of the evaluator (EC-9).

## D) Dependencies
- No new packages.

## E) Backend Needed?
No, off-core is a library.

## F) Operations
- **New dependencies → health check:** none
- **New state → `state`:** none
- **New secrets (names only):** none
- **Feature flag:** none
- **Changed limits:** none

## G) Cost drivers
- **AC-2 and AC-9 (equal decisions with and without a statement across the existing cases):** reuse the PROJ-12 example fixtures and the existing evaluator fixtures; one test compares every member of each pair · the spec lists no accepted cost drivers and this one is small; cheaper variant: compare only one decision of each kind.
- **AC-7 (each rule at start, middle and end):** a parameterized test · **not listed**, cheaper variant: one position per rule.

## H) Consequences
At the load from the spec (one string per evaluation):
- **Memory:** unchanged apart from the statement itself (one reference to the caller's string).
- **Response time:** one pass over the statement, linear in its length; 100,000 characters take well under a millisecond.
- **Storage growth:** none.
- **Running cost:** none.

## Decision Log
- **Decision:** carry the first line in the internal header and use it where `limitations` is built | **Simpler alternative:** build the decision as before and replace its first `limitations` line afterwards | **Why not enough:** it would rebuild and re-validate every decision a second time and spread the rule over two places; the header already carries the caller's members for both completed and error decisions. (2026-12-10)
- **Decision:** overloads instead of a parameter object or a builder | **Simpler alternative:** none simpler; a builder or options type would add a public type that no criterion needs | **Why not enough:** n/a, the overload is the simplest form AC-10 allows. (2026-12-10)
- **Decision:** a single left-to-right pass reports the first offending character, with the line-terminator rule taking precedence over the control-character rule for U+000A, U+000D and U+0085 | **Simpler alternative:** check each rule separately over the whole string | **Why not enough:** the message must name the first offending character's index; a single pass gives that directly and names the most specific rule. (2026-12-10)
