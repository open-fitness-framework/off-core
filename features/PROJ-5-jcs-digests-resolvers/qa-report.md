# QA Report: PROJ-5 JCS, SHA-256 Digests, Artifact Resolvers (#28)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · **Base commit:** `48f773a` + QA hardening, Java 21

## Result
**Production-ready:** Yes
- Acceptance criteria: 30 of 30 passed
- Edge cases: 11 of 11 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 open (1 hardening applied during QA, 2 observations)
- `./mvnw -B verify` green: 737 tests in off-core (107 new), coverage 99.0 % lines / 95.0 % branches (gates 90 / 85); spotless, Error Prone + NullAway, `-Werror`, javadoc, actionlint and the reproducible-JAR check pass. Java 25 runs in CI.

## Acceptance criteria
- ✅ AC-1: UTF-8, no whitespace or newline, members sorted, minimal escapes (`JcsTest.basicForm`, `escapes`).
- ✅ AC-2: `0.1`, `1.0`, `1e3`, `1E3`, `-0`, ±`9007199254740992`, 20-digit integers → `NOT_CANONICALIZABLE` at every number's pointer, in document order, no bytes (`notCanonicalizable`, `allNumbersReported`); ±(2^53−1) are written unchanged.
- ✅ AC-3: A.1 profile, A.2 credential, A.3 policy (key on the curve), A.4 request and A.5 decision: `Jcs.write(model)` equals the JCS of `toJson()` and of the original document; reading the bytes gives an equal model (`modelObjects`, `modelMatchesDocument`).
- ✅ AC-4: member order gives identical bytes; repeated writes under `tr-TR`, `ar-EG`, `hi-IN`, `de-DE`, `th-TH-u-nu-thai` and time zone `Pacific/Kiritimati` give identical bytes (`memberOrder`, `localeAndTimeZone`). Java 25 is covered by the CI matrix.
- ✅ AC-5: RFC 8785 §3.2.3 sorting vector and §3.2.2 string/literal vector with integer numbers; `"\u20ac"` sorts before `"\ud83d\ude00"`, which sorts before `"\ufb33"`. 500 random trees (control characters, non-ASCII, non-BMP, U+2028) give the same bytes as the independent erdtman RFC 8785 implementation, also from reordered, fully escaped, indented input (`crossCheck`).
- ✅ AC-6: `Jcs.parametersEqual`: member order ignored; array order, strings (NFC vs. NFD differ) and member presence (`{}` vs. `{"a":null}`) significant; non-integer numbers are `IllegalArgumentException`.
- ✅ AC-7: SHA-256 of the empty input, of `abc` and of bytes 0…255 (checked against Python `hashlib`), lowercase hex.
- ✅ AC-8: match → valid (same bytes); mismatch → exactly one `DIGEST_MISMATCH` at `""` with both digests in the message; any `id` accepted.
- ✅ AC-9: compact and pretty-printed JSON have different digests; verification of the pretty copy fails.
- ✅ AC-10: `Jcs.pin(id, tree | model)` returns the JCS bytes and an `ArtifactRef` that verifies; invalid `id` → `INVALID_URI` at `/id`; bytes copied out.
- ✅ AC-11: `DIGEST_MISMATCH` → `DIGEST_MISMATCH`, `NOT_CANONICALIZABLE` and `INVALID_PATH` → `INVALID_VALUE`, documented in `ViolationCode` (48 codes in total).
- ✅ AC-12: `ArtifactResolver.lookup` → `Found(stream)` / `Missing(reason)`; I/O failures are `OffException` (read errors from a stream, unreadable files).
- ✅ AC-13: `Resolution` is exactly `Verified`, `NotFound`, `DigestMismatch` or `ResourceLimit`; bytes exist only in `Verified`, created after the digest check.
- ✅ AC-14 / EC-11: exactly 16 MiB accepted, 16 MiB + 1 → `RESOURCE_LIMIT`; with an endless stream reading stops after limit + 1 bytes and the stream is closed; limit configurable 0 … `Integer.MAX_VALUE − 8`.
- ✅ AC-15 / EC-10: resolvers asked in order; the first finder decides (`DigestMismatch` and `ResourceLimit` never try the next); all missing → `NotFound` with all reasons; `OffException` propagates unchanged.
- ✅ AC-16: 400 concurrent resolutions on 8 threads give the right bytes; all types immutable; no cache.
- ✅ AC-17: found only for exactly `id` + digest; same `id` with two contents keeps both.
- ✅ AC-18: builder input is copied; the built resolver does not change when the builder is used again.
- ✅ AC-19: index read once at `open` (rewriting it later has no effect); `Validation` with all violations, no resolver for an invalid index. An index over the JSON document limit is `RESOURCE_LIMIT` (QA hardening, see below).
- ✅ AC-20: `WRONG_JSON_TYPE`, `MISSING_MEMBER`, `UNKNOWN_MEMBER`, `INVALID_URI`, `INVALID_DIGEST` at the expected pointers, collected over several entries.
- ✅ AC-21 / EC-7: 14 invalid paths (`""`, `./a.json`, `a/../b.json`, `..`, `.`, `C:/x.json`, `a:b`, `a\\b.json`, `/etc/passwd`, `a//b.json`, `a/`, NUL …) → `INVALID_PATH` at `…/path`; `..a`, `.hidden`, `ü.json`, nested paths are valid.
- ✅ AC-22: same `id` + digest → `DUPLICATE_ENTRY` at the second entry; same `id`, other digest valid.
- ✅ AC-23: exact `id` + digest lookup, no fallback to other digests of the `id`.
- ✅ AC-24: missing file (also deleted after `open`) → `NOT_FOUND` naming the path; other content → `DIGEST_MISMATCH`.
- ✅ AC-25: symlinked file and symlinked subdirectory pointing outside → `NOT_FOUND` with "outside" in the message, never opened; links inside are followed; a directory path is `NOT_FOUND`.
- ✅ AC-26: no `artifacts.json`, `artifacts.json` being a directory, missing directory, file instead of directory → `OffException`; syntax error / duplicate member → `Validation` with the PROJ-3 code.
- ✅ AC-27: `sha-256/<hex>` read for any `id`; missing → `NOT_FOUND`; other content → `DIGEST_MISMATCH`.
- ✅ AC-28: symlink under `sha-256/` to outside, and `sha-256/` itself linked outside → `NOT_FOUND`.
- ✅ AC-29: source check (`QualityTest`): no `java.net`, `java.time`, clock calls or non-final static fields in `canon`/`resolve`; `java.nio.file`/`java.io.File` only in the two directory resolvers and their helper `ConfinedFiles`.
- ✅ AC-30: every test of §4.1/§4.3 rules names the section in its display name; coverage gates hold (99.0 % / 95.0 %).

## Edge cases
- ✅ EC-1 `{}` / `[]` → 2 bytes · ✅ EC-2 `€` raw UTF-8, `\u001f`, `\"`, `\\` escaped, `/` not · ✅ EC-3 parameters equal / not equal · ✅ EC-4 uppercase digest already `INVALID_DIGEST` (PROJ-4, also in the index) · ✅ EC-5 zero bytes verify · ✅ EC-6 empty index · ✅ EC-7 see AC-21 · ✅ EC-8 two ids, one path · ✅ EC-9 uppercase file name not found · ✅ EC-10 tampered first resolver is final · ✅ EC-11 16 MiB / +1

## Bugs
- None open.
- **Hardening applied during QA:** `LocalDirectoryResolver.open` read the whole `artifacts.json` into memory before the JSON reader's 16 MiB document limit applied. It now reads at most limit + 1 bytes, so a huge index is `RESOURCE_LIMIT` (test `hugeIndex`).

## Security
- Path confinement: index paths are syntactically confined (AC-21) and additionally checked after resolving symbolic links against the directory's real path before opening; the same check guards the content-addressed resolver.
- Unverified bytes cannot leave `VerifiedResolution`; resolvers return only streams.
- Size limit enforced while reading; endless streams are cut at limit + 1 bytes.
- Observation (Low, not fixed): the link check and the open are two steps; someone who can modify the directory between them could swap in a link. The directory is trusted local input in all intended uses (conformance cases); documented here.
- Observation (Low, not fixed): `Jcs.write` recurses; a hand-built tree nested thousands of levels deep would overflow the stack. Trees from the PROJ-3 reader are limited to depth 64.

## Automated tests
- Unit: `JcsTest` (31), `DigestsTest` (6), `VerifiedResolutionTest` (14), `InMemoryResolverTest` (5), `LocalDirectoryResolverTest` (42), `ContentAddressedResolverTest` (7), `QualityTest` (2). No E2E framework (library).

## Screenshots
None: library without UI.
