# PROJ-3: Strict JSON Parsing, Typed Values, Timestamps

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-2 (CI): quality gates must run on this feature's PR

## User Stories
- As a developer of the OFE, OFC or OVA I want to read OFF JSON from bytes with every rule of specification §4.1 enforced so that no component accepts a document another component would reject.
- As a third-party implementer I want every rejection reported with a precise code and location so that I can fix my producer without reading off-core's code.
- As a developer of the evaluator I want typed values compared exactly and type- and unit-safe so that a requirement can never pass because of rounding, coercion or a unit mix-up.
- As the `off-conformance` suite I want identical inputs to yield identical results, including when limits are hit, so that outcomes can be compared across implementations.

## Out of Scope
- OFF object types and their field tables, deciding which fields need HTTPS or local identifiers, uniqueness of local identifiers within objects (PROJ-4)
- Writing JSON, JCS canonicalisation, parameter equality, digests (PROJ-5)
- Predicate evaluation of requirements and PASS/FAIL/UNKNOWN/CONFLICT (PROJ-10)
- Time windows, freshness, "in the future" relative to the evaluation instant (PROJ-9)
- Choosing the spec reason code for context-dependent violations (`INVALID_REQUEST`, `INVALID_PROFILE`, `INVALID_SIGNATURE`): the caller does that (PROJ-4, PROJ-6, PROJ-9)
- Unit conversion, QUDT lookups, Unicode normalization
- Network or file access (input is always bytes handed in by the caller)

## Acceptance Criteria

### Error model
- [ ] AC-1: Given any check of this feature, when it finds problems, then the result is a `Validation` that holds either the value or a non-empty list of `Violation`s, each with a `code`, a JSON Pointer (RFC 6901, `""` for the document) and an English message; checks never throw for invalid input.
- [ ] AC-2: Given several violations, when they are returned, then they are ordered by document position, then by code, and the same input always yields the same list.
- [ ] AC-3: Given any off-core violation code of this feature, then its documented mapping to a specification reason code exists: `RESOURCE_LIMIT` → `RESOURCE_LIMIT`; `NOT_AN_INTEGER`, `INTEGER_OUT_OF_RANGE`, `INVALID_DECIMAL`, `INVALID_INTEGER_STRING`, `INVALID_TYPED_VALUE`, `TYPE_MISMATCH`, `OPERATOR_NOT_ALLOWED` → `INVALID_VALUE`; `UNIT_MISMATCH` → `UNIT_MISMATCH`; `INVALID_TIMESTAMP`, `INVALID_DURATION` → `INVALID_TIME`; `JSON_SYNTAX`, `INVALID_ENCODING`, `DUPLICATE_MEMBER`, `INVALID_URI`, `HTTPS_REQUIRED`, `INVALID_LOCAL_ID`, `SPEC_VERSION_MISMATCH` → context-dependent (set by the caller).

### Strict JSON reader (§4.1)
- [ ] AC-4: Given valid UTF-8 JSON bytes, when they are read, then the result is a JSON tree in which every number keeps its exact original text and every string its exact code points.
- [ ] AC-5: Given an object with a duplicate member name at any depth, when it is read, then the document is rejected and every duplicate is reported as `DUPLICATE_MEMBER` with the pointer of the second occurrence.
- [ ] AC-6: Given input with comments, single-quoted strings, unquoted names, trailing commas, `NaN`, `Infinity`, leading zeros (`01`), leading `+`, unescaped control characters or non-whitespace after the top-level value, when it is read, then it is rejected with `JSON_SYNTAX` and the position (byte offset, line, column).
- [ ] AC-7: Given input with invalid UTF-8 (truncated sequences, overlong encodings, encoded surrogates such as `ED A0 80`, code points above U+10FFFF), a UTF-8 BOM, or UTF-16/UTF-32 encoding, when it is read, then it is rejected with `INVALID_ENCODING`.
- [ ] AC-8: Given a string with an escaped lone surrogate (`"\uD800"`, `"\uDC00"`, or a high surrogate not followed by a low one), when it is read, then it is rejected with `INVALID_ENCODING`; a correctly escaped pair (`"😀"`) is accepted.
- [ ] AC-9: Given strings with noncharacters (U+FFFE, U+FDD0) or private-use characters, when they are read, then they are accepted unchanged; composed and decomposed forms of the same character stay different strings.
- [ ] AC-10: Given a syntax, encoding or limit error, when reading stops, then exactly one violation is returned for it.

### Limits
- [ ] AC-11: Given the default limits, then they are: document 16 MiB, nesting depth 64, string length 1 MiB (after unescaping), number literal 1,000 characters, 100,000 members per object and 100,000 elements per array; the defaults are immutable and documented.
- [ ] AC-12: Given a document that exceeds any limit, when it is read, then it is rejected with `RESOURCE_LIMIT` naming the limit, and reading stops at the limit without building the rest of the tree.
- [ ] AC-13: Given a caller passes its own limits, when a document is read, then those limits apply; the same bytes with the same limits always give the same result.

### Integer-only subtrees and durations (§4.1, §4.2)
- [ ] AC-14: Given a `parameters` or `details` subtree, when it is checked, then every JSON number must use plain integer notation (`5`, `-12`, `0`); `5.0`, `5e0`, `0.5e1` and `-0` are rejected with `NOT_AN_INTEGER`, each with its pointer.
- [ ] AC-15: Given such a subtree, when a number is outside −9007199254740991 … 9007199254740991, then it is rejected with `INTEGER_OUT_OF_RANGE`; both boundaries are accepted.
- [ ] AC-16: Given a duration, when it is checked, then only plain integer notation from 0 to 9007199254740991 is accepted; negative values, fractions, exponents and strings are rejected with `INVALID_DURATION`.

### URIs, local identifiers, spec version (§4.1)
- [ ] AC-17: Given a value that must be an absolute URI, when it is checked, then it is accepted if it is an RFC 3986 `URI` with a scheme, ASCII only, without spaces and with valid percent-encoding; a fragment is allowed (`https://validator.example/issuer#key-1`). Relative references (`/path`, `//host/x`, `#frag`) and malformed values are rejected with `INVALID_URI`.
- [ ] AC-18: Given two URIs that differ only in case, percent-encoding or a trailing slash, when they are compared, then they are different; no normalization is applied.
- [ ] AC-19: Given a value that must be an HTTPS URI, when it is checked, then it must also have the scheme exactly `https` (lowercase), a non-empty host and no userinfo; otherwise it is rejected with `HTTPS_REQUIRED`.
- [ ] AC-20: Given a local identifier, when it is checked, then it must match `[A-Za-z][A-Za-z0-9_-]*` exactly; otherwise it is rejected with `INVALID_LOCAL_ID`.
- [ ] AC-21: Given a `specVersion`, when it is checked, then only the exact string `0.3-draft` is accepted; anything else (`0.3`, `0.3-DRAFT`, ` 0.3-draft`) is rejected with `SPEC_VERSION_MISMATCH`.

### Typed values (§4.2)
- [ ] AC-22: Given a typed value object, when it is parsed, then it must have `type` (`boolean`, `decimal`, `integer`, `string` or `iri`) and `value`, plus `unit` (absolute URI) exactly for `decimal` and `integer`; a missing or extra `unit`, an unknown `type` or any other member is rejected with `INVALID_TYPED_VALUE`.
- [ ] AC-23: Given a typed value, when its `value` has the wrong JSON type (a JSON number for `decimal`/`integer`, a string for `boolean`, a non-string for `string`/`iri`), then it is rejected with `INVALID_TYPED_VALUE`.
- [ ] AC-24: Given a `decimal` value, when it is parsed, then it must match `-?(0|[1-9][0-9]*)(\.[0-9]+)?` and must not be negative zero (`-0`, `-0.0`); otherwise `INVALID_DECIMAL`. Exponents, `+`, whitespace, `NaN` and `Infinity` are rejected.
- [ ] AC-25: Given an `integer` value, when it is parsed, then it must match `0|-?[1-9][0-9]*`; otherwise `INVALID_INTEGER_STRING`. There is no size limit on integer strings.
- [ ] AC-26: Given an `iri` value, when it is parsed, then it must be an absolute URI per AC-17.
- [ ] AC-27: Given two `decimal` values with the same unit, when they are compared, then exact decimal arithmetic is used: `"1.50" eq "1.5"` is true, `"0.1" lt "0.10000000000000000001"` is true; no rounding or tolerance applies.
- [ ] AC-28: Given a comparison, then the allowed operators are: `boolean`, `string`, `iri`: `eq`, `ne`; `decimal`, `integer`: `eq`, `ne`, `lt`, `lte`, `gt`, `gte`. Any other operator for the type yields `OPERATOR_NOT_ALLOWED`, not a boolean.
- [ ] AC-29: Given two typed values of different types (e.g. `integer` and `decimal`), when they are compared with any operator including `ne`, then the result is `TYPE_MISMATCH`, not a boolean; there is no integer-to-decimal coercion.
- [ ] AC-30: Given two values of the same numeric type with different units (exact string comparison), when they are compared with any operator including `ne`, then the result is `UNIT_MISMATCH`, not a boolean.
- [ ] AC-31: Given a parsed typed value, then its original `value` string is preserved exactly (`"1.50"` stays `"1.50"`).

### Timestamps (§4.2)
- [ ] AC-32: Given a timestamp, when it is parsed, then only `YYYY-MM-DDTHH:MM:SSZ` with uppercase `T` and `Z`, year 0001–9999, a real calendar date (including leap years: `2028-02-29` valid, `2027-02-29` invalid), hours 00–23, minutes 00–59 and seconds 00–59 is accepted.
- [ ] AC-33: Given a timestamp with lowercase `t`/`z`, a space instead of `T`, an offset (`+00:00`, `-00:00`), fractional seconds, second `60`, hour `24`, year `0000` or a year with more or fewer than 4 digits, when it is parsed, then it is rejected with `INVALID_TIMESTAMP`.
- [ ] AC-34: Given a valid timestamp, when it is parsed and formatted again, then the result is the identical string; ordering compares the instants.

### Determinism and constraints
- [ ] AC-35: Given the same input on Java 21 and Java 25, with any default locale and time zone of the JVM, then all results (values, violations, order, messages) are identical.
- [ ] AC-36: Given the package(s) of this feature, then they use no network, no file system, no clock and no global mutable state, and all public types are immutable and thread-safe.
- [ ] AC-37: Given each rule of §4.1 and §4.2 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: Empty input (0 bytes) or only whitespace → `JSON_SYNTAX`.
- EC-2: A top-level scalar (`"x"`, `42`) → accepted by the reader; whether an object is required is decided by the caller (PROJ-4).
- EC-3: Duplicate member names that differ only in escaping (`"a"` and `"a"`) → duplicates (`DUPLICATE_MEMBER`), compared after unescaping.
- EC-4: A duplicate member inside a subtree that also contains a syntax error later → only the syntax error is reported (reading stops).
- EC-5: The empty string as URI or local identifier → `INVALID_URI` / `INVALID_LOCAL_ID`.
- EC-6: `parameters` is an empty object or contains only strings, booleans, `null`, nested arrays → accepted; only numbers are restricted.
- EC-7: Number literal of exactly 1,000 characters → accepted; 1,001 → `RESOURCE_LIMIT`. Same boundary logic for every limit (at the limit accepted, above rejected).
- EC-8: Decimal `"0.0"` and `"0"` → valid and equal; `"-0.5"` valid; `".5"`, `"5."`, `"05"` invalid.
- EC-9: Comparing `boolean` `true` with `true` via `eq` → true; via `lt` → `OPERATOR_NOT_ALLOWED`.
- EC-10: Timestamp `9999-12-31T23:59:59Z` and `0001-01-01T00:00:00Z` → valid.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md` (records, `Validation<T>`, `Violation`, JSpecify, no exceptions for invalid input).
- Specification ambiguities, already raised on `open-fitness-framework/off-specification`; link them in the code where the interim behaviour is implemented:
  - [off-specification#7](https://github.com/open-fitness-framework/off-specification/issues/7): absolute URI with fragment (AC-17)
  - [off-specification#8](https://github.com/open-fitness-framework/off-specification/issues/8): `iri` typed values limited to ASCII URIs (AC-26)
  - [off-specification#9](https://github.com/open-fitness-framework/off-specification/issues/9): integer notation in `parameters`, `details` and durations (AC-14, AC-16)
- If one of these issues is resolved differently before this feature is built, the factory asks in its issue instead of following this spec.

## Open Questions
- [ ] _none_

## Product Decisions
- PROJ-3 provides building blocks; PROJ-4 applies them to OFF object fields: §4.1/§4.2 become testable rule by rule without a model (2026-11-28).
- Strict Unicode: invalid UTF-8, lone surrogates (raw or escaped) and the BOM are rejected; noncharacters allowed; no normalization. Digests cover bytes, so one document must have one byte form (2026-11-28).
- Integer notation only (`5`, not `5.0`/`5e0`/`-0`) in `parameters`/`details` and durations: one notation per value; issue raised against the spec (2026-11-28).
- Absolute URI = RFC 3986 `URI` with scheme, fragment allowed: Appendix A uses `#key-1` identifiers. HTTPS means lowercase `https`, a host and no userinfo (2026-11-28).
- Configurable limits with defaults (16 MiB, depth 64, 1 MiB strings, 1,000-character numbers, 100,000 members/elements) reported as `RESOURCE_LIMIT`; checked while reading (2026-11-28).
- Two levels of codes: fine-grained off-core codes with a documented mapping to spec reason codes. Syntax/encoding/limit errors stop reading; everything else is collected (2026-11-28).
- Type or unit mismatch in a comparison is an error, never `false`, so `ne` cannot pass by accident (2026-11-28).
- Timestamps exactly `YYYY-MM-DDTHH:MM:SSZ`, years 0001–9999, no offsets, no leap seconds; exact round trip (2026-11-28).
- Superseded in part by PROJ-16 (2026-11-28): the specification issues are decided; absolute URIs with fragment (off-specification#7), ASCII `iri` values (#8) and integer notation (#9) are now the rules of §4.1/§4.2, no longer interim behaviour.
