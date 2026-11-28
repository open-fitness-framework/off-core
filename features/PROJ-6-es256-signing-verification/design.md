# Design: PROJ-6 Report Credential Signing (ES256) and Strict Verification

**Spec:** [spec.md](spec.md)

## A) Components
```
off-core (module org.openfitnessframework.off.core)
+-- ...core
|   +-- ViolationCode                + MALFORMED_JWS, INVALID_HEADER, UNSUPPORTED_ALGORITHM,
|                                      INVALID_SIGNATURE (→ INVALID_SIGNATURE), UNKNOWN_KEY (→ UNTRUSTED_ISSUER)
+-- ...core.jose                     (new, exported) §6.1 credential payload, §8.1 ES256 JWS
|   +-- ReportSigner                 sign(credential, kid, Signer) → compact JWS bytes; MEDIA_TYPE "application/vc+jwt"
|   +-- Signer                       SPI: publicKey() (P-256), sign(bytes) → 64 bytes R‖S
|   +-- SoftwareSigner               Signer from a private P-256 JWK or PKCS#8 (DER or PEM)
|   +-- P256PublicKey                a validated P-256 public key (from ECPublicKey, PublicKeyJwk or x/y)
|   +-- KeyLookup                    SPI: (issuer, kid, alg) → P256PublicKey or none
|   +-- InMemoryKeyLookup (+Builder) list of (issuer, kid, key); exact strings, ES256 only
|   +-- ReportVerifier               verify(jws bytes, KeyLookup[, JsonLimits]) → Validation<VerifiedReport>
|   +-- VerifiedReport               authenticated credential + original payload bytes + key (+ kid)
+-- ...core.jose.internal            (not exported)
    +-- Base64Url                    strict decoder (alphabet, no padding, canonical unused bits) and encoder
    +-- P256                         curve constants, on-curve check, d·G, JDK key conversion
```

## B) Data model
Nothing is stored; everything is an immutable value in memory.
- **JWS:** ASCII bytes `header-b64 "." payload-b64 "." signature-b64`, base64url without padding.
- **Protected header:** exactly the JCS bytes of `{"alg":"ES256","cty":"vc","kid":<kid>,"typ":"vc+jwt"}`.
- **Payload:** exactly the JCS bytes of the credential (PROJ-5), no `vc` wrapper, no JWT claims.
- **Signature:** 64 bytes, R‖S, 32 bytes each, big-endian (IEEE P1363).
- **P256PublicKey:** the two 32-byte coordinates; equal when the coordinates are equal.
- **InMemoryKeyLookup:** an immutable map (issuer, kid) → key.
- **VerifiedReport:** credential, a private copy of the decoded payload bytes, the key, the `kid`.

## C) Technical decisions
- **JDK crypto only.** ES256 with `SHA256withECDSAinP1363Format` (64-byte R‖S directly, no DER conversion). A new `Signature` instance per call: no shared state, thread-safe. No JOSE library at runtime (stack rule).
- **Signing writes JCS and checks itself.** `ReportSigner` checks that `kid` is an HTTPS URI (PROJ-3 URI check; otherwise `IllegalArgumentException` before the signer is called), writes header and payload with PROJ-5 `Jcs`, asks the `Signer` for the signature and verifies it with the signer's own public key before returning. A signature of the wrong length (e.g. DER) or one that does not verify → `IllegalStateException` with a clear message, no JWS. A signer public key that is not a valid P-256 key is also an `IllegalStateException` (misconfigured signer).
- **Validated key type.** Verification keys are `P256PublicKey`, which can only be created for a point on P-256 with the P-256 parameters (`IllegalArgumentException` otherwise). Because `KeyLookup` returns this type, a bad key is rejected when the lookup is built, never during verification (AC-24).
- **Software signer.** Accepts a JWK (`kty` `EC`, `crv` `P-256`, `x`, `y`, `d`; optional `kid`, `alg` = `ES256`, `use` = `sig`; anything else rejected) read with the strict PROJ-3 reader, or PKCS#8 DER / PEM (`-----BEGIN PRIVATE KEY-----`). It checks `d` in 1 … n−1, computes d·G and requires it to equal (x, y) for a JWK, which also proves the point is on the curve. Errors are `IllegalArgumentException`s whose messages never repeat the input; `toString` shows only the public coordinates.
- **Strict compact parser of our own.** `ReportVerifier` works on the original bytes in the order of AC-20:
  1. **Size:** more bytes than the document limit (`JsonLimits.maxDocumentBytes`, 16 MiB) → `RESOURCE_LIMIT`, before anything is decoded.
  2. **Compact form:** exactly three non-empty parts, each strict base64url (alphabet `A–Z a–z 0–9 - _`, no `=`, no whitespace, length mod 4 ≠ 1, zero unused bits) → else `MALFORMED_JWS`.
  3. **Header:** strict JSON (PROJ-3), an object with exactly `alg`, `typ`, `cty`, `kid`, all strings; `typ` = `vc+jwt`, `cty` = `vc`, `kid` an HTTPS URI → else `INVALID_HEADER`. Member order and whitespace are not checked.
  4. **Algorithm:** `alg` exactly `ES256` → else `UNSUPPORTED_ALGORITHM`; the lookup is not called.
  5. **Payload:** read with PROJ-4 `FitnessReportCredential.read(bytes, limits)`; all violations are kept with their payload pointers. If the payload is not even a JSON object with a string `issuer`, verification stops here and the lookup is not called.
  6. **Key:** `KeyLookup.find(issuer, kid, "ES256")`; none → `UNKNOWN_KEY`. Keys in the header or report are never used (the header cannot even carry one).
  7. **Signature:** exactly 64 bytes, R and S in 1 … n−1, and ES256 verification over the original ASCII bytes `header-b64 "." payload-b64` → else `INVALID_SIGNATURE`. Nothing is re-serialised. High-S signatures are accepted (the JDK does not enforce low-S).
- **One violation per failing step, all payload violations.** Steps 1–4, 6 and 7 end verification with exactly one violation at pointer `""` (the JWS as a whole; the message names the member). If the payload has violations but a readable `issuer`, key and signature are still checked, so a report with e.g. an unsupported extension is only reported as such when its signature is genuine (EC-10); at most one key or signature violation follows the payload violations. A result is valid only when all steps pass.
- **Result.** `VerifiedReport` holds the credential read from exactly the decoded payload bytes, so it equals `FitnessReportCredential.read(payloadBytes)` (AC-21).
- **Codes.** `MALFORMED_JWS`, `INVALID_HEADER`, `UNSUPPORTED_ALGORITHM`, `INVALID_SIGNATURE` map to spec `INVALID_SIGNATURE`; `UNKNOWN_KEY` maps to `UNTRUSTED_ISSUER`; documented in `ViolationCode` and the verifier Javadoc.
- **Test keys.** Two P-256 key pairs generated once for this feature, stored as JSON files in `src/test/resources/keys/` with a `"warning": "TEST ONLY – never use in production"` member next to the JWK, plus a README. PKCS#8 forms are derived in the tests, so no other private key is committed. off-specification#17 has no official test keys yet.
- **Nimbus cross-check (test scope).** Nimbus verifies off-core JWS; off-core verifies Nimbus JWS with the OFF header and a JCS or pretty-printed payload; Nimbus-built attacks (`alg` `none`, `HS256` with the public key as secret, extra header member, DER signature) are rejected with the codes of AC-13–AC-18.
- **Thread safety, no global state.** All types are immutable; the only static fields are constants (curve parameters). No network, file, or clock access in `jose` (checked by a source test like PROJ-5's).

## D) Dependencies
- No new runtime dependency.
- `com.nimbusds:nimbus-jose-jwt` (already managed in the parent POM) in **test scope** of `off-core`.

## E) Backend needed?
No. Library feature without storage, service or network.

## Decision Log
| Decision | Alternative | Trade-off |
|---|---|---|
| Static façades `ReportSigner.sign`, `ReportVerifier.verify` | Configured verifier instances | Stateless, trivially thread-safe; limits and lookup are parameters |
| `P256PublicKey` value type returned by `KeyLookup` | `java.security.interfaces.ECPublicKey` | Guarantees validated keys at build time (AC-24); converters to/from `ECPublicKey` and `PublicKeyJwk` keep it interoperable |
| Pointer `""` for JWS-level violations | Pointers into the header | Header and payload pointers would be ambiguous in one list; payload violations keep their payload pointers |
| d·G with a BigInteger Montgomery ladder for JWK/PKCS#8 | Parse the optional public key from PKCS#8 | PKCS#8 often has no public key; d·G works for both and validates JWK `x`/`y`. Not constant-time, acceptable for a test/dev signer (spec out of scope: production key generation) |
| Continue to key + signature after payload violations with readable `issuer` | Stop after payload violations | Required by EC-10 ("signature verified, then UNSUPPORTED_EXTENSION"); approved in the check phase |
