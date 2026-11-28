# Design: PROJ-5 JCS, SHA-256 Digests, Artifact Resolvers

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core
|   +-- OffException                 new: unchecked, only for resolver I/O failures
|   +-- ViolationCode                + NOT_CANONICALIZABLE, DIGEST_MISMATCH, INVALID_PATH
+-- ...core.json
|   +-- JsonConvertible              new: "has a JSON tree" (toJson); every model record implements it
+-- ...core.canon                    (new, exported) §4.1 JCS + §4.3 digests
|   +-- Jcs                          write(JSON tree | model) → Validation<bytes>;
|   |                                parametersEqual(a, b); pin(id, tree | model) → PinnedArtifact
|   +-- PinnedArtifact               producer result: JCS bytes + ArtifactRef that verifies against them
|   +-- Digests                      sha256(bytes) → Digest; verify(ArtifactRef, bytes) → Validation
+-- ...core.resolve                  (new, exported) artifact resolution
|   +-- ArtifactResolver             SPI: lookup(ArtifactRef) → Found(stream) | NotFound(reason); I/O → OffException
|   +-- VerifiedResolution           off-core's wrapper: chain of resolvers + size limit (16 MiB default)
|   +-- Resolution                   result: Verified(bytes) | NotFound | DigestMismatch | ResourceLimit
|   +-- InMemoryResolver (+Builder)  by id and digest, immutable after build()
|   +-- LocalDirectoryResolver       directory + artifacts.json, by id and digest, paths confined
|   +-- ContentAddressedResolver     directory + sha-256/<hex>, by digest only
+-- ...core.model.internal
    +-- ArtifactIndexReader          strict check of artifacts.json with the PROJ-4 reader helpers
```

## B) Data model
Nothing is stored beyond immutable values in memory:
- **JCS bytes:** a fresh `byte[]` per call. Only for trees whose numbers are plain integers within ±(2^53−1); anything else gives `NOT_CANONICALIZABLE` at each offending number and no bytes.
- **Digest:** the PROJ-4 `Digest` (`sha-256`, 64 lowercase hex characters) of exactly the given bytes.
- **In-memory resolver:** a map from (id, digest value) to a private copy of the bytes, filled by the builder.
- **Local directory resolver:** the real path of the directory and the index entries (id, digest, path), read once when the resolver is created. Files are read only when an artifact is resolved.
- **Content-addressed resolver:** only the real path of the directory.
- **Index file `artifacts.json`:** `{"artifacts": [{"id": <absolute URI>, "digest": <digest object>, "path": <relative path>} …]}`, nothing else.

## C) Technical decisions
- **Own JCS writer over the PROJ-3 tree.** Because only integers in ±(2^53−1) are allowed, RFC 8785's number rule reduces to "write the plain integer text" (the PROJ-3 reader already guarantees no leading zeros, and `-0` is excluded). Members are sorted with Java's `String` order, which is exactly UTF-16 code unit order. Strings use the RFC 8785 escapes: `\"`, `\\`, `\b`, `\f`, `\n`, `\r`, `\t`, other control characters as `\u00xx` (lowercase hex), everything else as UTF-8. No locale, time zone or floating point is involved, so the bytes are the same on every JVM.
- **erdtman `java-json-canonicalization` as an independent test cross-check, not at runtime.** The library takes a JSON string and converts every number to `double`; using it would need a string round trip and would bring an old JAR without a module name into the module graph (`-Xlint:all -Werror` rejects that). Tests compare our output with the library's on many trees (RFC 8785 vectors plus generated ones), the same pattern as Nimbus for JOSE.
- **Model objects through their tree.** A small interface `JsonConvertible` (one method `toJson()`) is added to all model records, so `Jcs.write(model)` and `Jcs.pin(id, model)` are simply "write `model.toJson()`". Reading the bytes back with the model's `read(bytes)` gives an equal model (tested for every top-level type).
- **Parameter equality** (`Jcs.parametersEqual`) compares the JCS bytes of the two objects. Parameters of valid models are integer-only (PROJ-4/15 check), so a non-canonicalizable number here is a programming error → `IllegalArgumentException`.
- **Digests and verification.** `Digests.sha256` uses the JDK `MessageDigest` (new instance per call: no shared state). `Digests.verify(ref, bytes)` returns the bytes as a valid result, or one `DIGEST_MISMATCH` at pointer `""` whose message names the expected and the actual digest. The `id` is not looked at.
- **Resolver SPI is minimal.** A resolver only answers "found (here is a stream)" or "not found (reason)", or throws `OffException` for I/O. It never verifies; that is the wrapper's job, so a careless resolver cannot hand out unverified bytes.
- **Verified resolution.** `VerifiedResolution` asks the resolvers in order; the first that finds the artifact decides. It reads at most limit + 1 bytes while hashing them; more than the limit → `ResourceLimit` (exactly the limit is fine). Then the digest decides between `Verified` and `DigestMismatch`. The stream is always closed. `NotFound` from every resolver → `NotFound` with all reasons. The limit defaults to 16 MiB (16 × 1024 × 1024 bytes) and is configurable (1 … `Integer.MAX_VALUE − 8`).
- **Result type instead of `Validation`.** `Resolution` is a sealed type with four cases, because "not found" is a normal outcome that callers (PROJ-9) translate into their own reason codes, not a rule violation. `DigestMismatch` and `ResourceLimit` expose their `ViolationCode` (`DIGEST_MISMATCH`, `RESOURCE_LIMIT`).
- **Byte arrays are copied** at every boundary (builder input, `Verified.bytes()`, `PinnedArtifact.bytes()`), and these result types are final classes rather than records (records with arrays would compare by reference).
- **Index check reuses the PROJ-4 reader** (`MISSING_MEMBER`, `UNKNOWN_MEMBER`, `WRONG_JSON_TYPE`, `INVALID_URI`, `INVALID_DIGEST`), plus `INVALID_PATH` at `…/path` and `DUPLICATE_ENTRY` at the second entry with the same id and digest. Violations are in document order. A path that the operating system cannot represent is also `INVALID_PATH`.
- **Path confinement.** The directory's real path is fixed at creation. On resolution the entry's file is resolved to its real path (following symbolic links); if it is missing → `NotFound`; if it lies outside the directory or is not a regular file → `NotFound` with the reason, and the file is never opened. The same rule applies to `sha-256/<hex>` in the content-addressed resolver. A missing directory or index file, or one that cannot be read, is an `OffException`; invalid JSON in it is a `Validation` with the PROJ-3 violations.
- **Codes.** `NOT_CANONICALIZABLE` → `INVALID_VALUE`, `INVALID_PATH` → `INVALID_VALUE` (off-core code, only for the index), `DIGEST_MISMATCH` → `DIGEST_MISMATCH`. Documented in `ViolationCode`.
- **Thread safety and no global state.** All resolvers and the wrapper are immutable after construction; every call works on local state only. No network classes are used, no clock, no cache.

## D) Dependencies
- No new runtime dependency.
- `io.github.erdtman:java-json-canonicalization` (already managed in the parent POM) in **test scope** only, as the independent JCS cross-check.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
- **Own JCS writer; erdtman only in tests** | **Alternative:** erdtman at runtime as listed in `docs/stack.md` | **Trade-off:** our tree already has exact integers and sorted-by-UTF-16 strings are one line in Java; avoids a string round trip, `double` conversion and an automatic module without a stable name. The library still guards correctness as a test oracle (2026-11-28)
- **`Resolution` sealed type** | **Alternative:** `Validation<byte[]>` with a `NOT_FOUND` code | **Trade-off:** keeps "not found" out of the rule-violation codes, as approved in the review of the issue (2026-11-28)
- **`JsonConvertible` on model records** | **Alternative:** one `Jcs.write` overload per model type | **Trade-off:** one-line change per record, one API for all present and future models (2026-11-28)
- **`artifacts.json` format as in the spec** | **Alternative:** wait for off-conformance#2 | **Trade-off:** the issue is open and has not adopted another format (2026-11-28)

## Implementation notes
- Built as planned: `canon` (`Jcs`, `Digests`, `PinnedArtifact`) and `resolve` (`ArtifactResolver` with `Lookup.Found`/`Lookup.Missing`, `VerifiedResolution`, `Resolution`, three resolvers, package-private `ConfinedFiles` for path confinement); `ArtifactIndexReader` in `model.internal`; both new packages exported.
- `VerifiedResolution` needs at least one resolver; the limit is 0 … `Integer.MAX_VALUE − 8` bytes.
- `InMemoryResolver.Builder.add` rejects an `id` that is not an absolute URI (`IllegalArgumentException`, programming error).
- A path containing NUL is `INVALID_PATH` in the index; any other path the operating system rejects at resolution time is "missing" with the reason.
- erdtman's implementation accepts only an object or array at the top, so the cross-check wraps each random tree in an array.
- Content-addressed lookup: on a case-insensitive file system an uppercase file name could match; off-core only ever asks for the lowercase name (EC-9 is tested on Linux).
