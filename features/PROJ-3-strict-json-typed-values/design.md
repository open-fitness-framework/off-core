# Design: PROJ-3 Strict JSON Parsing, Typed Values, Timestamps

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- org.openfitnessframework.off.core            (shared result model, used by every later feature)
|   +-- Validation<T>        either the value or a non-empty list of violations
|   +-- Violation            code + JSON Pointer + English message (+ optional position in the bytes)
|   +-- ViolationCode        every off-core code, each with its documented spec reason code
|   +-- SourcePosition       byte offset, line, column (only for reader errors)
+-- ...core.json                                  (§4.1: reading JSON bytes)
|   +-- OffJson              entry point: parse(bytes) / parse(bytes, limits)
|   +-- JsonLimits           the six limits, immutable defaults, caller-defined copies
|   +-- JsonValue tree       JsonObject, JsonArray, JsonString, JsonNumber, JsonBoolean, JsonNull
|   +-- JsonPointer          builds RFC 6901 pointers (escaping of "~" and "/")
|   +-- JsonNumbers          integer-only check for parameters/details subtrees
|   +-- internal (not exported)
|       +-- StrictJsonReader one pass over the bytes: UTF-8 decoding, syntax, limits, duplicates
+-- ...core.value                                 (§4.1 identifiers, §4.2 values and time)
    +-- Uris                 absolute URI and HTTPS URI checks
    +-- Identifiers          local identifier and specVersion checks
    +-- TypedValue           one typed value (type, original value string, unit)
    +-- ValueType            boolean, decimal, integer, string, iri
    +-- ComparisonOperator   eq, ne, lt, lte, gt, gte
    +-- TypedValues          parse a typed value object, compare two typed values
    +-- Timestamps           parse and format YYYY-MM-DDTHH:MM:SSZ
    +-- Durations            plain integer seconds 0 … 2^53−1
```

## B) Data model
Nothing is stored. The library only turns bytes into values:
- **JSON tree:** objects keep their members in document order; numbers keep their exact original text (no conversion to floating point); strings keep their exact code points (no normalization).
- **Violation:** code, JSON Pointer (`""` = whole document), English message, and for reader errors the position (byte offset from 0, line and column from 1; the column counts characters, a line ends at a line feed).
- **Limits:** document 16 MiB (16,777,216 bytes), nesting depth 64 (an object or array at the top level is depth 1), string 1 MiB (1,048,576 bytes of UTF-8 after unescaping, member names included), number literal 1,000 characters, 100,000 members per object, 100,000 elements per array. A value exactly at a limit is accepted, one above is rejected.
- **Typed value:** type, the original `value` string (`"1.50"` stays `"1.50"`, booleans keep `true`/`false`), unit (only for `decimal`/`integer`). Numbers are compared as `BigDecimal`/`BigInteger`, never `double`.
- **Timestamp:** a `java.time.Instant` at whole seconds between 0001-01-01 and 9999-12-31.

## C) Technical decisions
- **Own strict reader instead of Jackson:** the spec needs things a general JSON library does not offer together: rejecting lone surrogates (escaped and raw), BOMs and UTF-16/32, keeping exact number text, reporting every duplicate member with its pointer, byte/line/column positions, and stopping exactly at a limit. A small reader of our own does exactly this and nothing more, and adds no runtime dependency. Jackson stays reserved for later features (JSON Schema in PROJ-4/7).
- **One pass, stop at the first hard error:** syntax, encoding and limit errors stop reading immediately and yield exactly one violation; nothing after that point is built. Duplicate members do not stop reading; all of them are collected. If a hard error comes later, only the hard error is reported (EC-4).
- **No recursion:** the reader keeps its own stack of open objects/arrays, so even a caller-defined depth limit of thousands cannot crash the JVM with a stack overflow.
- **Encoding errors are told apart from syntax errors:** a NUL byte in the first two bytes or a UTF-16/32 byte order mark means UTF-16/32 → `INVALID_ENCODING`; a UTF-8 BOM → `INVALID_ENCODING`; a non-ASCII character outside a string is `INVALID_ENCODING` if its bytes are not valid UTF-8, otherwise `JSON_SYNTAX`.
- **Pointer of reader errors:** the pointer names the value being read when reading stopped (e.g. `/a/1`), so a producer finds the place even without the position.
- **Checks work on the tree or on strings:** URI, HTTPS, local ID, specVersion and timestamp checks accept a string or a `JsonValue` (a non-string gets the check's own code). Integer-only, duration and typed-value checks need the JSON type and therefore take a `JsonValue`. Every check takes the pointer of the node it checks, so PROJ-4 can report exact locations.
- **Codes and reason codes:** one `ViolationCode` enum; each code states its spec reason code (`RESOURCE_LIMIT`, `INVALID_VALUE`, `UNIT_MISMATCH`, `INVALID_TIME`) or "context-dependent" (empty), exactly as AC-3 lists.
- **Order:** violations come in document order (member order of the JSON), and at the same place sorted by code name. Every check is a pure function, so the same input always gives the same list.
- **Typed value errors:** structure problems (not an object, missing/extra member, unknown `type`, wrong JSON type of `value`/`unit`, `unit` present or missing wrongly) are `INVALID_TYPED_VALUE`; a malformed `decimal` / `integer` string is `INVALID_DECIMAL` / `INVALID_INTEGER_STRING`; a `unit` or `iri` value that is not an absolute URI is `INVALID_URI` (reuse of the AC-17 check; the caller maps it).
- **Comparisons return results or errors, never a misleading `false`:** different types → `TYPE_MISMATCH`; same numeric type, different unit → `UNIT_MISMATCH`; operator not allowed for the type → `OPERATOR_NOT_ALLOWED` (if both a type mismatch and a disallowed operator apply, both are reported).
- **URIs:** a hand-written RFC 3986 `URI` grammar check (scheme, authority incl. IPv6 literals, path, query, fragment, percent-encoding, ASCII only). URIs are compared as exact strings, nothing is normalized. HTTPS additionally needs scheme `https` (lowercase), a non-empty host and no userinfo; a value that is not even an absolute URI gets `INVALID_URI` only.
- **Timestamps without formatter libraries:** parsed and formatted by hand with fixed digit positions, so neither locale nor time zone of the JVM can influence the result; no clock is read.
- **Spec ambiguities:** the interim behaviour is linked in code comments to off-specification #7 (fragment in absolute URIs), #8 (`iri` limited to ASCII URIs) and #9 (integer notation).
- **Determinism and safety:** no static mutable state, all public types are records or enums, messages are built without `String.format`, nothing reads the network, files or the clock.

## D) Dependencies
- No new packages. Only the JDK and JSpecify (already present).

## E) Backend needed?
No. This is a library feature without storage, service or network.

## Decision Log
- **Own strict reader** | **Alternative:** Jackson 3 streaming parser with extra checks | **Trade-off:** more own code to test, but exact control over UTF-8, surrogates, positions and limits, and no runtime dependency yet (2026-11-28)
- **Iterative reader with explicit stack** | **Alternative:** recursive descent | **Trade-off:** slightly harder to read, but safe for any caller-defined depth limit (2026-11-28)
- **String limit counted in UTF-8 bytes after unescaping** | **Alternative:** count characters | **Trade-off:** "1 MiB" in the spec reads as bytes; bytes are also what a producer controls (2026-11-28)
- **`INVALID_URI` for bad `unit`/`iri` values inside a typed value** | **Alternative:** `INVALID_TYPED_VALUE` | **Trade-off:** reuses the AC-17 rule and code (AC-26 refers to it), the caller maps it to its reason code (2026-11-28)
- **`Violation` carries an optional `SourcePosition`** | **Alternative:** position only in the message | **Trade-off:** one more optional field, but producers and tests can rely on byte offset/line/column (2026-11-28)

## Implementation
- Built as planned: `Validation`, `Violation`, `ViolationCode`, `SourcePosition` in the base package; `json` (reader, tree, limits, pointers, integer-only check) and `value` (URIs, identifiers, typed values, timestamps, durations). The module now exports `json` and `value`; `json.internal` stays hidden. JSpecify is `requires static transitive`, because `@Nullable` appears in the public API.
- **Deviation – exact comparison without `BigDecimal`:** QA showed that comparing two 1 MiB `integer`/`decimal` strings via `BigInteger`/`BigDecimal` took about 30 seconds (the conversion is quadratic). Comparisons now work directly on the validated strings in linear time; a test checks they agree with `BigDecimal.compareTo`. The accessors `decimalValue()`/`integerValue()` still convert on request.
- **Deviation – positions and pointers built on demand:** the reader stores only one pointer token per open container and counts columns incrementally, so 50,000 nesting levels or 100,000 duplicate members stay linear in time and memory.
- The integer-only check walks the subtree with an explicit stack as well, so caller-defined deep trees cannot overflow the Java stack.
