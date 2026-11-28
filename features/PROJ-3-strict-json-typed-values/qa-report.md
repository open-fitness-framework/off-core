# QA Report: PROJ-3 Strict JSON Parsing, Typed Values, Timestamps (#15)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · **Commit:** `7615229` (code), Java 21

## Result
**Production-ready:** Yes
- Acceptance criteria: 37 of 37 passed (AC-35 verified on Java 21 locally; Java 25 runs in CI)
- Edge cases: 10 of 10 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 open (2 performance findings fixed during QA, see below)

## Acceptance criteria
- ✅ AC-1: every check returns `Validation` (value or non-empty `Violation` list with code, RFC 6901 pointer, English message); no exception for invalid input (`ValidationTest`, all check tests).
- ✅ AC-2: violations in document order, same place ordered by code (`TypedValuesTest.collected`, `typeMismatch`, `OffJsonTest.allDuplicates`); repeated runs equal.
- ✅ AC-3: `ViolationCode.specReasonCode()` mapping exactly as listed, context-dependent codes return empty (`ValidationTest.reasonCodeMapping`).
- ✅ AC-4: exact number text and code points (`OffJsonTest.exactTree`, `utf8Boundaries`).
- ✅ AC-5: every duplicate at any depth reported as `DUPLICATE_MEMBER` at the later occurrence (`allDuplicates`, `manyDuplicates`).
- ✅ AC-6: comments, single quotes, unquoted names, trailing commas, `NaN`, `Infinity`, `01`, `+1`, control characters, trailing content → `JSON_SYNTAX` with byte offset, line, column (58 parameterised cases, `position`, `columnInCharacters`).
- ✅ AC-7: invalid UTF-8 (truncated, overlong, `ED A0 80`, above U+10FFFF), UTF-8 BOM, UTF-16/32 → `INVALID_ENCODING`.
- ✅ AC-8: escaped lone surrogates rejected, escaped pair accepted.
- ✅ AC-9: U+FFFE, U+FDD0, private use accepted unchanged; composed ≠ decomposed.
- ✅ AC-10: exactly one violation per syntax/encoding/limit error, also with earlier duplicates.
- ✅ AC-11: `JsonLimits.DEFAULTS` = 16 MiB, 64, 1 MiB, 1,000, 100,000, 100,000; immutable record, documented.
- ✅ AC-12: each limit tested at the limit (accepted) and one above (`RESOURCE_LIMIT`, message names the limit, position at the point where reading stopped).
- ✅ AC-13: caller limits apply; same bytes + limits → equal results.
- ✅ AC-14: `5.0`, `5e0`, `0.5e1`, `-0` → `NOT_AN_INTEGER` with pointer.
- ✅ AC-15: ±9007199254740991 accepted, ±9007199254740992 → `INTEGER_OUT_OF_RANGE`.
- ✅ AC-16: durations 0…9007199254740991; negative, fraction, exponent, string → `INVALID_DURATION`.
- ✅ AC-17: RFC 3986 absolute URIs incl. fragment, IPv6/IPvFuture; relative references and malformed values → `INVALID_URI` (90 cases).
- ✅ AC-18: case, percent-encoding and trailing-slash variants stay different.
- ✅ AC-19: scheme exactly `https`, host, no userinfo, else `HTTPS_REQUIRED`.
- ✅ AC-20: `[A-Za-z][A-Za-z0-9_-]*` exactly, else `INVALID_LOCAL_ID`.
- ✅ AC-21: only `0.3-draft`; `0.3`, `0.3-DRAFT`, ` 0.3-draft` → `SPEC_VERSION_MISMATCH`.
- ✅ AC-22: members, `unit` rules, unknown type, extra members → `INVALID_TYPED_VALUE`.
- ✅ AC-23: wrong JSON type of `value` → `INVALID_TYPED_VALUE`.
- ✅ AC-24: decimal grammar and negative zero → `INVALID_DECIMAL`.
- ✅ AC-25: integer grammar → `INVALID_INTEGER_STRING`; 500-digit and 1 MiB integers accepted.
- ✅ AC-26: `iri` must be an absolute URI (`INVALID_URI`, interim per off-specification#8).
- ✅ AC-27: `"1.50" eq "1.5"`, `"0.1" lt "0.10000000000000000001"`; exact comparison cross-checked against `BigDecimal` on 90,000 pairs.
- ✅ AC-28: allowed operators per type; others → `OPERATOR_NOT_ALLOWED`.
- ✅ AC-29: different types → `TYPE_MISMATCH` for every operator including `ne`.
- ✅ AC-30: different units → `UNIT_MISMATCH` for every operator including `ne`.
- ✅ AC-31: original `value` string kept (`"1.50"`).
- ✅ AC-32: format, years 0001–9999, leap years (`2028-02-29` valid, `2027-02-29` invalid), hour/minute/second ranges.
- ✅ AC-33: lowercase `t`/`z`, space, offsets, fractions, second 60, hour 24, year 0000, 3/5-digit years → `INVALID_TIMESTAMP`.
- ✅ AC-34: parse → format gives the identical string; ordering via `Instant`.
- ✅ AC-35: identical results under 6 locales (incl. `tr-TR`, Thai digits) × 3 time zones (`DeterminismTest`); messages built without locale-dependent formatting. Java 25 is covered by the CI matrix.
- ✅ AC-36: no network, file, clock; all static fields final (`DeterminismTest.noGlobalMutableState`); public types are records/enums/stateless classes.
- ✅ AC-37: every test display name names §4.1 or §4.2; coverage 99.8 % lines, 97.7 % branches (gate 90/85).

## Edge cases
- ✅ EC-1: empty input and whitespace only → `JSON_SYNTAX` at offset 0 / end.
- ✅ EC-2: top-level `"x"`, `42` accepted.
- ✅ EC-3: `"a"` and `"a"` are duplicates.
- ✅ EC-4: duplicate followed by syntax error → only `JSON_SYNTAX`.
- ✅ EC-5: empty string → `INVALID_URI` / `INVALID_LOCAL_ID`.
- ✅ EC-6: empty `parameters`, strings, booleans, `null`, nested arrays accepted.
- ✅ EC-7: number of 1,000 characters accepted, 1,001 rejected; same boundary test for every limit.
- ✅ EC-8: `"0.0"` = `"0"`, `"-0.5"` valid; `".5"`, `"5."`, `"05"` invalid.
- ✅ EC-9: boolean `true eq true` → true, `lt` → `OPERATOR_NOT_ALLOWED`.
- ✅ EC-10: `9999-12-31T23:59:59Z` and `0001-01-01T00:00:00Z` valid.

## Findings fixed during QA
- **F-1 (would have been Medium, fixed):** comparing two 1 MiB `integer`/`decimal` values took about 30 s (quadratic `BigInteger`/`BigDecimal` parsing) → denial-of-service risk for the evaluator. Now linear: 9–13 ms (`ExactComparisonTest.longValues`).
- **F-2 (would have been Medium, fixed):** 100,000 duplicate members on one line took about 7 s (column counted from the line start each time) and 50,000 nesting levels ran out of memory (full pointer stored per level). Now 83 ms and linear memory (`manyDuplicates`, `deepNesting`).

## Security
- Input is untrusted bytes: no recursion in the reader or the integer-only walk (no stack overflow for any caller-defined depth), all limits enforced while reading, linear-time positions, comparisons and pointers. Regular expressions (decimal/integer grammar) have no backtracking risk.
- No network, file system, clock, reflection or global mutable state. No secrets involved.
- Known and accepted: `JsonNumber.bigDecimalValue()` throws `NumberFormatException` for exponents beyond `BigDecimal` range (e.g. `1e9999999999`); documented, the reader itself never converts numbers.

## Automated tests
- Unit: 376 tests in off-core (JUnit 5 + AssertJ), all green. `./mvnw -B verify` green (Spotless, Error Prone + NullAway, `-Werror`, JaCoCo, javadoc doclint). actionlint and reproducible-JAR check green.
- E2E: not applicable (library without UI).

## Screenshots
None: no UI.
