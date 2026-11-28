# QA Report: PROJ-6 Report Credential Signing (ES256) and Strict Verification (#34)

**Spec:** [spec.md](spec.md) · **Design:** [design.md](design.md)
**Tested on:** 2026-11-28 · **Base commit:** branch `factory/34`, Java 21

## Result
**Production-ready:** Yes
- Acceptance criteria: 30 of 30 passed
- Edge cases: 12 of 12 passed
- Bugs: Critical 0 · High 0 · Medium 0 · Low 0 open (1 found and fixed during testing, see below)
- `./mvnw -B verify` green: 897 tests in off-core (160 new in `jose`), coverage 98.7 % lines / 94.5 % branches overall, `jose` packages 96.2 % / 90.3 % (gates 90 / 85); spotless, Error Prone + NullAway, `-Werror`, javadoc pass. Java 25 runs in CI.

## Acceptance criteria
- ✅ AC-1: the result matches `[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+\.[A-Za-z0-9_-]+`, is ASCII and the signature decodes to 64 bytes (`ReportSignerTest.compactSerialization`).
- ✅ AC-2: decoded header is exactly `{"alg":"ES256","cty":"vc","kid":…,"typ":"vc+jwt"}`; payload equals `Jcs.write(credential)`; no `vc` wrapper, no `iss`/`exp` (`jcsHeaderAndPayload`).
- ✅ AC-3: `""`, `key-1`, `http://…`, `urn:…`, `https://u@h/k` → `IllegalArgumentException`; the signer is never called (`kidMustBeHttps`).
- ✅ AC-4: a signer that signs with another key, returns DER, 63 bytes, 64 zero bytes, or has a P-384 public key → `IllegalStateException`, no JWS (`wrongKeySigner`, `derSigner`, `brokenSigners`).
- ✅ AC-5: signing twice gives the same header and payload segments, and both JWS verify (`deterministicHeaderAndPayload`).
- ✅ AC-6: `ReportSigner.MEDIA_TYPE` = `application/vc+jwt` (plus `TYP`, `CTY`, `ALG`), with Javadoc.
- ✅ AC-7: `Signer` = `publicKey()` + `sign(bytes)` → 64-byte R‖S; the software signer's signatures verify with the JDK (`signsRawSignatures`).
- ✅ AC-8: JWK (also with `kid`, `alg` `ES256`, `use` `sig`), PKCS#8 DER and PEM give the same key and valid signatures (`jwkWithOptionalMembers`, `pkcs8DerAndPem`).
- ✅ AC-9: 19 malformed or mismatching JWKs (non-JSON, duplicate member, extra `x5c`, `alg` `ES384`, `use` `enc`, `d` of the other key, wrong `x`, short `d`, `d` = 0, `d` = n, padded `x`, `kty` `RSA`, `crv` `P-384`, missing `d`, numeric `d`), a point off the curve, PKCS#8 of P-384/RSA/garbage, and 5 malformed PEMs → `IllegalArgumentException` (`badJwk`, `pointNotOnCurve`, `badPkcs8`, `badPem`).
- ✅ AC-10: `toString` shows only `x`/`y`; no exception message contains `d` (base64url, decimal or hex), and no cause is attached (`toStringWithoutPrivateKey`, `messagesWithoutPrivateKey`, `badJwk`).
- ✅ AC-11: valid JWS → `VerifiedReport` with credential, payload bytes, key and `kid`; 600+ random, truncated and mutated inputs never throw (`validJws`, `neverThrows`).
- ✅ AC-12 / EC-12: exactly 16 MiB is processed (→ `MALFORMED_JWS` for a dot-free input), 16 MiB + 1 → `RESOURCE_LIMIT`; a caller limit is honoured and the lookup is not called (`documentLimit`, `customLimit`).
- ✅ AC-13: two/four parts, empty parts, padding, whitespace, newline, `+`/`/`, non-zero unused bits in header, payload or signature, length mod 4 = 1, non-ASCII → `MALFORMED_JWS` (`malformedJws` ×16, `nonCanonicalHeaderAndPayload`).
- ✅ AC-14: non-JSON, duplicate `kid`, array, string, missing members, `typ` `JWT`/`vc+ld+jwt`/`VC+JWT`, `cty` `VC`, `kid` not HTTPS or not a string, non-string `alg`/`typ`, and every extra member (`jwk`, `jku`, `x5u`, `x5c`, `x5t`, `crit`, `b64`, `zip`, `iss`, `exp`) → `INVALID_HEADER`; another member order and whitespace verify (`invalidHeader` ×18, `additionalHeaderMember` ×10, `headerOrderAndWhitespace`).
- ✅ AC-15: `none`, `HS256`, `RS256`, `ES384`, `ES512`, `PS256`, `EdDSA`, `es256`, `""` → `UNSUPPORTED_ALGORITHM`, lookup called 0 times (`unsupportedAlgorithm`).
- ✅ AC-16 / EC-6: duplicate member (`DUPLICATE_MEMBER` at `/id`), BOM and invalid UTF-8 (`INVALID_ENCODING`), `vc` wrapper (`UNKNOWN_MEMBER` `/vc` + `MISSING_MEMBER`s), non-string `issuer`, non-object payload → lookup not called; JWT claims `iss`, `exp`, `nbf`, `iat`, `sub`, `jti` → `UNKNOWN_MEMBER` at the claim; a pretty-printed valid payload is accepted.
- ✅ AC-17 / EC-7: unknown issuer, issuer only with another `kid`, empty lookup → `UNKNOWN_KEY`; the lookup gets payload `issuer`, header `kid` and `ES256`. The header cannot carry a key (AC-14).
- ✅ AC-18 / EC-8 / EC-9 / EC-11: wrong test key, DER, 63/65/1 bytes, R or S = 0 or n, a flipped bit → `INVALID_SIGNATURE`; low-S and high-S of the same signature both verify (`wrongKey`, `derSignature`, `signatureRange`, `lowAndHighS`).
- ✅ AC-19: payload replaced by the pretty-printed A.2 or prefixed with a space, header re-ordered or with trailing space, each with the original signature → `INVALID_SIGNATURE`.
- ✅ AC-20: header before algorithm, algorithm before payload, key before signature; payload violations first, then at most one key violation (`orderHeaderAlgorithmPayload`, `orderKeySignature`, `payloadThenKey`); one violation at `""` for all non-payload steps (`assertOnly`).
- ✅ AC-21: `payloadBytes()` equals the decoded segment (copied on every call), `credential()` equals `FitnessReportCredential.read(payloadBytes)`.
- ✅ AC-22: `MALFORMED_JWS`, `INVALID_HEADER`, `UNSUPPORTED_ALGORITHM`, `INVALID_SIGNATURE` → `INVALID_SIGNATURE`; `UNKNOWN_KEY` → `UNTRUSTED_ISSUER`; documented in `ViolationCode` and the `ReportVerifier` Javadoc; 53 codes in total (`codeMapping`, `ViolationCodeMappingTest.allCodes`).
- ✅ AC-23: `InMemoryKeyLookup` from (issuer, kid, `P256PublicKey` | `ECPublicKey` | `PublicKeyJwk`); exact strings (trailing `/`, upper case do not match), only `ES256`; duplicate (issuer, kid) rejected.
- ✅ AC-24: P-384 key, point off the curve, short or padded coordinates, coordinates ≥ p → `IllegalArgumentException` when the key/lookup is built; `KeyLookup` returns only validated `P256PublicKey`s, so verification never meets an invalid key.
- ✅ AC-25: `src/test/resources/keys/test-key-1.json` and `test-key-2.json` carry `"warning": "TEST ONLY – never use in production …"`, plus a README; PKCS#8 forms are derived in the tests, no other private key is committed (`testKeysMarked`).
- ✅ AC-26: Nimbus verifies off-core's JWS (4 header members, payload = JCS); off-core verifies Nimbus JWS with a JCS and a pretty-printed payload (`NimbusCrossCheckTest`).
- ✅ AC-27: Nimbus `alg` `none` (`MALFORMED_JWS` with empty signature, `INVALID_HEADER` with one appended), `HS256` keyed with the public key bytes (`UNSUPPORTED_ALGORITHM`, lookup not called), extra `jwk` member with the attacker's key (`INVALID_HEADER`), DER signature (`INVALID_SIGNATURE`).
- ✅ AC-28: Appendix A.2 signed with test key 1 (`kid` `https://validator.example/issuer/keys/test-1`) verifies and the credential round-trips (`appendixA2`).
- ✅ AC-29: source check: no `java.net`, `java.nio.file`, `java.io.File`, `java.time`, clock calls or non-final statics in `jose`; 64 parallel sign + verify runs on 8 threads succeed (`JoseQualityTest`).
- ✅ AC-30: every rejection rule has tests whose display names start with the spec section (`§8.1`, `§6.1 / §8.1`, `§4.1 / §8.1`, `§8.1 / §8.3`); coverage gates hold.

## Edge cases
- ✅ EC-1 four / two parts → `MALFORMED_JWS` · ✅ EC-2 `header.payload.` → `MALFORMED_JWS` · ✅ EC-3 duplicate `kid` → `INVALID_HEADER` · ✅ EC-4 `typ` `JWT` / `vc+ld+jwt` → `INVALID_HEADER` · ✅ EC-5 `alg` `none`: empty signature → `MALFORMED_JWS`, non-empty → `UNSUPPORTED_ALGORITHM` · ✅ EC-6 BOM → `INVALID_ENCODING`; `{"vc":…}` → `UNKNOWN_MEMBER` / `MISSING_MEMBER` · ✅ EC-7 other `kid` → `UNKNOWN_KEY` · ✅ EC-8 wrong-key pair → `INVALID_SIGNATURE` · ✅ EC-9 R = 0 / S = n → `INVALID_SIGNATURE` · ✅ EC-10 `credentialStatus` + E4: genuine signature → only `UNSUPPORTED_EXTENSION`; forged → `UNSUPPORTED_EXTENSION` + `INVALID_SIGNATURE` · ✅ EC-11 low-S and high-S both verify · ✅ EC-12 16 MiB processed, + 1 → `RESOURCE_LIMIT`.

## Bugs
- **Fixed during testing (was High for d = n − 1 only):** the d·G Montgomery ladder of the software signer threw "point at infinity" for the private scalar n − 1, because the auxiliary point reaches infinity in the last step. Infinity is now handled for both ladder points; `P256Test.multiplyGenerator` compares d·G with the JDK for random keys and checks d = 1, 2 and n − 1.

## Security
- `alg` confusion: only the exact string `ES256` passes, before any key lookup; HMAC with the public key as secret is rejected without touching keys.
- Key injection: the header must have exactly four members, so `jwk`, `jku`, `x5u`, `x5c` are impossible; the key comes only from the caller's lookup.
- Signature malleability: DER and wrong lengths rejected; R/S range checked before the JDK call; high-S accepted as the spec requires.
- Canonicalisation attacks: the signature is checked over the original segment bytes; non-canonical base64url (unused bits) is rejected so a JWS has one textual form.
- Invalid-curve keys: `P256PublicKey` checks the curve parameters and the point; the software signer checks d·G = (x, y).
- Private key leakage: `toString` and exception messages never contain `d` or the input text; causes from providers are not attached.
- Resource use: the size is checked before decoding; header and payload use the PROJ-3 limits.
- Observations (no change): a custom `KeyLookup` that throws propagates its exception (documented: lookups must not throw). The d·G ladder uses `BigInteger` and is not constant-time. It runs once when a software signer is created, and the software signer is meant for tests, development and simple producers (spec: out of scope for production key generation).

## Automated tests
- Unit: `ReportSignerTest` (13), `SoftwareSignerTest` (31), `ReportVerifierTest` (85), `KeyLookupTest` (4), `NimbusCrossCheckTest` (6), `JoseQualityTest` (3), `internal.P256Test` (5), `internal.Base64UrlTest` (13). E2E: not applicable (library).

## Screenshots
None: library without UI.
