# PROJ-5: JCS, SHA-256 Digests, Artifact Resolvers

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3 (JSON tree, `Validation`/`Violation`, limits, integer rule).
- PROJ-4 (`ArtifactRef` and digest object, conversion of model objects to a JSON tree, member rules and codes): must be merged before this feature is built.
- Followed by PROJ-6 (signing uses JCS bytes of the payload), PROJ-7 (parameter equality), PROJ-9 (resolving the request's profile, policy and reports), PROJ-13 (the adapter resolves through `artifacts.json`).

## User Stories
- As a developer of the OFE (producer) I want to write any OFF object as canonical JCS bytes and get its digest, so that I can publish it and pin it with an `ArtifactRef` that other implementations reproduce.
- As a developer of the OVA (evaluator) I want every resolved artifact to be digest-verified before I use it, so that a resolver or mirror can never slip in different bytes.
- As a developer of the OVA I want to compare `parameters` exactly as §4.1 defines it, so that matching does not depend on member order or number formatting.
- As the `off-conformance` suite and the conformance adapter I want to resolve all artifacts of a case from a local directory with an index file, without network access.

## Out of Scope
- HTTP or any other network resolver, and the controls of §13 (scheme, redirect, timeout): they belong to the components (PRD non-goals).
- Caching, retries, mirrors with their own authentication.
- Deciding what a missing artifact means (`INVALID_PROFILE`, `POLICY_UNAVAILABLE`, report exclusion): PROJ-9.
- Reading the resolved bytes as OFF objects: PROJ-4, PROJ-15, PROJ-6.
- Digest algorithms other than `sha-256`.
- Writing `artifacts.json` files (only reading them).

## Acceptance Criteria

### JCS output (RFC 8785, §4.1)
- [ ] AC-1: Given any PROJ-3 JSON tree, when it is written as JCS, then the result is a `Validation` holding the RFC 8785 bytes: UTF-8, no BOM, no insignificant whitespace, no trailing newline, object members sorted by their UTF-16 code units, strings with the minimal RFC 8785 escapes.
- [ ] AC-2: Given a tree with a number that is not an integer in plain notation within −9007199254740991 … 9007199254740991 (e.g. `0.1`, `1.0`, `1e3`, `-0`, `9007199254740992`), when it is written as JCS, then no bytes are produced and `NOT_CANONICALIZABLE` is reported at every such number's pointer.
- [ ] AC-3: Given any valid model object of PROJ-4 or PROJ-15, when it is written as JCS, then the bytes equal the JCS bytes of its JSON tree; reading those bytes again gives an equal model.
- [ ] AC-4: Given the same tree with members in a different order, when it is written as JCS, then the bytes are identical; writing the same tree twice, on Java 21 and Java 25, with any default locale and time zone, gives identical bytes.
- [ ] AC-5: Given the RFC 8785 test vectors that use only integer numbers (including strings with control characters, non-ASCII and characters outside the BMP, and member sorting by UTF-16 code units, e.g. `"\u20ac"` vs. `"\ud83d\ude00"`), when they are written, then the output equals the expected bytes.

### Parameter equality (§4.1)
- [ ] AC-6: Given two `parameters` objects, when they are compared, then they are equal exactly when their JCS bytes are equal: member order is insignificant; array order, strings, and the presence of a member are significant (`{}` ≠ `{"a": null}`).

### Digests and verification (§4.3)
- [ ] AC-7: Given any bytes, when their digest is computed, then the result is a PROJ-4 digest object with `algorithm` `sha-256` and the 64-character lowercase hexadecimal SHA-256 of exactly those bytes; the empty byte sequence gives `e3b0c442…b855`.
- [ ] AC-8: Given an `ArtifactRef` and bytes, when they are verified, then the result is valid if the SHA-256 of the bytes equals `digest.value`; otherwise `DIGEST_MISMATCH` with the expected and the actual digest in the message. The `id` is not checked.
- [ ] AC-9: Given a JSON document and a pretty-printed copy of it, when both are digested, then the digests differ (byte digests, not JCS digests).
- [ ] AC-10: Given a model object or JSON tree, when the producer helper "JCS bytes with `ArtifactRef`" is used with an `id`, then it returns the JCS bytes and an `ArtifactRef` whose digest verifies against exactly those bytes.
- [ ] AC-11: Given `DIGEST_MISMATCH`, then it maps to the specification reason code `DIGEST_MISMATCH`, and `NOT_CANONICALIZABLE` maps to `INVALID_VALUE`; both are documented.

### Resolver interface and verified resolution
- [ ] AC-12: Given the resolver interface, then resolving an `ArtifactRef` yields either the bytes (as a stream or with a known length), "not found", or an I/O error as unchecked `OffException`.
- [ ] AC-13: Given any resolver used through off-core's verified resolution, when an artifact is resolved, then the caller receives exactly one of: verified bytes, `NOT_FOUND`, `DIGEST_MISMATCH`, `RESOURCE_LIMIT`; bytes are never returned without a successful digest check.
- [ ] AC-14: Given the size limit (default 16 MiB, configurable), when a resolver delivers more bytes than the limit, then reading stops at the limit and `RESOURCE_LIMIT` is returned; exactly at the limit the bytes are accepted (if the digest matches).
- [ ] AC-15: Given a chain of resolvers, when an artifact is resolved, then they are asked in their configured order; the first that finds it decides (verified bytes, `DIGEST_MISMATCH` or `RESOURCE_LIMIT`, never trying the next one); `NOT_FOUND` from all of them gives `NOT_FOUND`; an I/O error propagates.
- [ ] AC-16: Given a resolver or wrapper, then it uses no network, keeps no cache, has no global state, and is safe to use from several threads at once.

### In-memory resolver
- [ ] AC-17: Given bytes added with an `id`, then the digest is computed on adding and the resolver returns those bytes for exactly that `id` and digest; another `id` with the same digest, or the same `id` with another digest, is `NOT_FOUND`.
- [ ] AC-18: Given an in-memory resolver after construction, then it is immutable; adding works only through its builder.

### Local directory resolver with `artifacts.json`
- [ ] AC-19: Given a directory with `artifacts.json`, when the resolver is created, then the index is read once with the PROJ-3 reader and checked; the result is a `Validation` holding the resolver or all violations, and no resolver exists for an invalid index.
- [ ] AC-20: Given the index, then it is an object with exactly `artifacts`, an array (may be empty) of entries with exactly `id` (absolute URI), `digest` (PROJ-4 digest object) and `path`; other members are `UNKNOWN_MEMBER`; missing ones `MISSING_MEMBER`.
- [ ] AC-21: Given `path`, then it must be non-empty, relative, use `/` as separator, and contain no `..` or `.` segment, no empty segment, no backslash, no drive letter or colon, and no leading `/`; otherwise `INVALID_PATH`.
- [ ] AC-22: Given two entries with the same `id` and the same digest, then `DUPLICATE_ENTRY` is reported at the second; the same `id` with different digests is valid.
- [ ] AC-23: Given a valid index, when an artifact is resolved, then the entry with exactly that `id` and digest is used; if the `id` exists only with other digests, the result is `NOT_FOUND`.
- [ ] AC-24: Given an entry whose file is missing at resolution time, then the result is `NOT_FOUND`; whose file has other content, then `DIGEST_MISMATCH`.
- [ ] AC-25: Given an entry whose path, after resolving symbolic links, lies outside the directory, then it is never read; the result is `NOT_FOUND` and the reason is in the message.
- [ ] AC-26: Given a directory without `artifacts.json` or with an unreadable one, when the resolver is created, then an `OffException` (I/O) is thrown; invalid JSON in the file is a `Validation` with the PROJ-3 violation.

### Content-addressed directory resolver
- [ ] AC-27: Given a directory, when an artifact is resolved, then the file `sha-256/<digest value>` is read, independent of the `id`; a missing file is `NOT_FOUND`, a file with other content `DIGEST_MISMATCH`.
- [ ] AC-28: Given a symbolic link under `sha-256/` that points outside the directory, then it is not read; the result is `NOT_FOUND`.

### Quality
- [ ] AC-29: Given the package(s) of this feature, then they use no network, no clock and no global mutable state; file access happens only in the two directory resolvers.
- [ ] AC-30: Given each rule of §4.1 (JCS, parameter equality) and §4.3 covered here, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: JCS of an empty object `{}` → the 2 bytes `{}`; of an empty array `[]` → `[]`.
- EC-2: JCS of the string `"€"` → written as UTF-8, not escaped; `"\u001f"` → `"\u001f"`; `"\""` and `"\\"` → escaped; `"/"` → not escaped.
- EC-3: Parameters `{"a": 1, "b": [1, 2]}` and `{"b": [1, 2], "a": 1}` → equal; `{"b": [2, 1], "a": 1}` → not equal.
- EC-4: `ArtifactRef` digest in uppercase hex → already invalid in PROJ-4; verification never sees it.
- EC-5: Resolver returns 0 bytes for an artifact whose digest is the empty-input digest → verified.
- EC-6: Index with `"artifacts": []` → valid; every lookup is `NOT_FOUND`.
- EC-7: `path` `"./a.json"`, `"a/../b.json"`, `"C:/x.json"`, `"a\\b.json"`, `"/etc/passwd"` → `INVALID_PATH`.
- EC-8: Two index entries with different `id`s pointing to the same `path` → valid (the digest check decides).
- EC-9: Content-addressed file name in uppercase hex → not found (only lowercase names are looked up).
- EC-10: Chain where the first resolver returns tampered bytes and the second has the right ones → `DIGEST_MISMATCH` (the second is not asked).
- EC-11: Artifact of exactly 16 MiB with the default limit → accepted; 16 MiB + 1 byte → `RESOURCE_LIMIT`.

## Technical Requirements (optional)
- Follows `docs/stack.md` and `docs/design-system.md`; JCS output must not change numbers (no binary floating point for OFF numbers).
- The `artifacts.json` format is proposed to `off-conformance` in [off-conformance#2](https://github.com/open-fitness-framework/off-conformance/issues/2); if `off-conformance` adopts a different format before this feature is built, the factory asks in its issue.

## Open Questions
- [ ] _none_

## Product Decisions
- JCS output accepts only integers in ±(2^53−1); every other number is `NOT_CANONICALIZABLE`. All OFF numbers satisfy this, and RFC 8785's double serialisation would otherwise change values silently (2026-11-28).
- Parameter equality is JCS byte equality, as §4.1 defines (2026-11-28).
- Digests are byte digests; verification checks only the digest, not the `id`. A helper writes JCS bytes plus `ArtifactRef` for producers (2026-11-28).
- One resolver interface; off-core's wrapper always verifies the digest and enforces a size limit (16 MiB default). In a chain the first resolver that finds the artifact decides; `DIGEST_MISMATCH` is final (2026-11-28).
- Three implementations: in-memory (by `id` and digest), local directory with `artifacts.json` (by `id` and digest, paths confined to the directory), content-addressed directory (`sha-256/<hex>`, by digest only) (2026-11-28).
- `artifacts.json` is an object with `artifacts`, so the format can grow; off-core proposes it to `off-conformance` (2026-11-28).
