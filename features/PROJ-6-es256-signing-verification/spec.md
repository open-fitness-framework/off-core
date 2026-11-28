# PROJ-6: Report Credential Signing (ES256) and Strict Verification

**Status:** Planned
**Created:** 2026-11-28

## Dependencies
- PROJ-3 (strict JSON reader, limits, `Validation`/`Violation`, URI checks).
- PROJ-4 (`FitnessReportCredential` model, strict payload reading).
- PROJ-5 (JCS bytes for header and payload): must be merged before this feature is built.
- Followed by PROJ-8 (key lookup from a `TrustPolicy`, definition authorization), PROJ-9 (authentication step of the evaluation, deduplication), PROJ-11 (producer helpers), PROJ-13 (adapter `sign` and `verify`).

## User Stories
- As a developer of the OFE (producer) I want to sign a report credential with my own key infrastructure (KMS/HSM) through a small interface, and get a JWS that every OFF verifier accepts, so that our reports are interoperable.
- As a developer of the OVA (evaluator) I want verification to reject every form §8.1 forbids – `alg` `none`, HMAC, DER signatures, extra header members, reformatted payloads, keys not authorized for the issuer – so that no forged or malformed report reaches evaluation.
- As a third-party implementer I want a clear code for each rejection, so that I can see why my report is not accepted.
- As the `off-conformance` suite I want the adversarial cases of §8.1 to be rejected identically, and the original payload bytes to be available after verification.

## Out of Scope
- Key lookup from a `TrustPolicy`, `allowedDefinitions` (`UNAUTHORIZED_DEFINITION`), constraint combination: PROJ-8.
- Credential validity at `evaluatedAt` (`validFrom`/`validUntil`), subject against the request, freshness, deduplication, `REPORT_ID_EQUIVOCATION`: PROJ-9.
- KMS and HSM signers (OFE), key distribution, key rotation services.
- Credential status (E4), status-list credentials, signing of decisions.
- Other algorithms or securing mechanisms (COSE, Data Integrity proofs, JWT claims).
- Generating keys for production; the software signer is for tests, development and simple producers.

## Acceptance Criteria

### Signing (§6.1, §8.1)
- [ ] AC-1: Given a valid `FitnessReportCredential`, a `kid` and a `Signer`, when the credential is signed, then the result is a JWS Compact Serialization `base64url(header) "." base64url(payload) "." base64url(signature)` without padding, as ASCII bytes.
- [ ] AC-2: Given a signed JWS, then its protected header bytes are exactly the JCS bytes of `{"alg":"ES256","cty":"vc","kid":<kid>,"typ":"vc+jwt"}`, and its payload bytes are exactly the JCS bytes of the credential (PROJ-5); there is no `vc` wrapper and no JWT claim.
- [ ] AC-3: Given a `kid` that is not an HTTPS URI, when signing, then an `IllegalArgumentException` is thrown and nothing is signed.
- [ ] AC-4: Given a `Signer` that returns a signature that does not verify with its own public key (wrong key, DER encoding, wrong length), when signing, then an `IllegalStateException` with a clear message is thrown and no JWS is returned.
- [ ] AC-5: Given the same credential and `kid` signed twice, then header and payload bytes are identical; the signatures may differ, and both verify.
- [ ] AC-6: Given the media type, then `application/vc+jwt` is available as a documented constant.

### Signer interface and software signer
- [ ] AC-7: Given the `Signer` interface, then it provides its P-256 public key and signs given bytes with ES256, returning exactly 64 bytes (R‖S, 32 bytes each).
- [ ] AC-8: Given a private P-256 key as JWK (`kty` `EC`, `crv` `P-256`, `x`, `y`, `d`) or as PKCS#8 (DER bytes or PEM text), when a software signer is created, then it signs as AC-7 requires.
- [ ] AC-9: Given a private key that is not P-256, whose `d` does not match `x`/`y`, whose point is not on the curve, or a malformed JWK/PKCS#8, when a software signer is created, then an `IllegalArgumentException` is thrown.
- [ ] AC-10: Given a software signer, then its `toString` and any exception message never contain the private key.

### Verification (§8.1)
- [ ] AC-11: Given JWS bytes and a key lookup ((`issuer`, `kid`, `alg`) → P-256 public key or none), when verified, then the result is a `Validation` holding the authenticated credential, the original payload bytes and the key used, or the violations; verification never throws for invalid input.
- [ ] AC-12: Given JWS bytes larger than the PROJ-3 document limit (16 MiB by default), then `RESOURCE_LIMIT` is returned before any decoding.
- [ ] AC-13: Given JWS bytes that are not exactly three non-empty parts separated by `.`, or contain characters outside the base64url alphabet, padding `=`, whitespace, or a non-canonical base64url encoding (non-zero unused bits), then `MALFORMED_JWS` is returned.
- [ ] AC-14: Given a header that is not strict JSON (PROJ-3), or does not have exactly the members `alg`, `typ`, `cty`, `kid`, or has `typ` other than `vc+jwt`, `cty` other than `vc`, or a `kid` that is not an HTTPS URI, then `INVALID_HEADER` is returned; any additional member (`jwk`, `jku`, `x5u`, `x5c`, `crit`, `b64`, …) is rejected. Header member order and whitespace are not checked.
- [ ] AC-15: Given `alg` other than exactly `ES256` (`none`, `HS256`, `RS256`, `ES384`, `es256`), then `UNSUPPORTED_ALGORITHM` is returned, and the key lookup is not called.
- [ ] AC-16: Given a payload that is not a valid report credential under PROJ-3/PROJ-4 (duplicate members, invalid UTF-8, unknown members, a `vc` wrapper, JWT claims such as `iss` or `exp`), then all PROJ-3/PROJ-4 violations are returned with pointers into the payload; if `issuer` cannot be read, the key lookup is not called. A payload that is valid but not formatted as JCS is accepted.
- [ ] AC-17: Given the key lookup returns no key for (`issuer`, `kid`, `ES256`), then `UNKNOWN_KEY` is returned; a key carried in the report or header is never used.
- [ ] AC-18: Given a signature that is not exactly 64 bytes (e.g. DER), has R or S outside 1 … n−1, or does not verify with ES256 over the original bytes `header-b64 "." payload-b64`, then `INVALID_SIGNATURE` is returned; high-S signatures that verify are accepted.
- [ ] AC-19: Given a JWS whose payload was reformatted (whitespace, member order) after signing, or whose header was re-encoded, then `INVALID_SIGNATURE` is returned; verification never re-serialises or canonicalises before checking the signature.
- [ ] AC-20: Given the checks, then they run in the order compact form → header → algorithm → payload → key → signature; the first failing step among compact form, header, algorithm, key and signature ends verification with exactly one violation; the payload step reports all PROJ-3/PROJ-4 violations.
- [ ] AC-21: Given a successfully verified JWS, then the returned payload bytes are exactly the decoded payload segment, and the returned credential equals reading those bytes with PROJ-4.
- [ ] AC-22: Given the codes of this feature, then each is documented with its mapping: `MALFORMED_JWS`, `INVALID_HEADER`, `UNSUPPORTED_ALGORITHM`, `INVALID_SIGNATURE` → `INVALID_SIGNATURE`; `UNKNOWN_KEY` → `UNTRUSTED_ISSUER`; PROJ-3/PROJ-4 codes as defined there.

### Key lookup
- [ ] AC-23: Given the key lookup interface, then an in-memory implementation from a list of (`issuer`, `kid`, public key) entries is included; it matches `issuer` and `kid` as exact strings and only for `ES256`.
- [ ] AC-24: Given a public key handed to the lookup or verification that is not a valid P-256 point, then it is rejected when the lookup is built (`IllegalArgumentException`), never at verification time.

### Interoperability and test keys
- [ ] AC-25: Given two fixed P-256 test key pairs in the test resources, then they are marked "TEST ONLY – never use in production", and no other private key is committed.
- [ ] AC-26: Given a JWS signed by off-core, then Nimbus JOSE+JWT (test scope) verifies it with the public key; given a JWS signed by Nimbus with exactly the OFF header and a JCS or non-JCS payload, then off-core verifies it.
- [ ] AC-27: Given Nimbus-created JWS with `alg` `none`, `HS256` (with the public key bytes as secret), an extra header member, or a DER signature, then off-core rejects each with the code of AC-13–AC-18.
- [ ] AC-28: Given the credential of Appendix A.2 with a test key in place of the example key (off-specification#17), when it is signed and verified, then verification succeeds and the credential round-trips.

### Quality
- [ ] AC-29: Given the package(s) of this feature, then they use no network, no file system (except reading test resources in tests), no clock and no global mutable state, and the signer, verifier and lookup are thread-safe.
- [ ] AC-30: Given each rejection rule of §8.1 and the signature binding of §6.1, then at least one test names the spec section in its display name, and the `off-core` coverage gates (≥ 90 % lines, ≥ 85 % branches) hold.

## Edge Cases
- EC-1: JWS with four parts (JWE-like) or two parts → `MALFORMED_JWS`.
- EC-2: Empty signature part (`header.payload.`) → `MALFORMED_JWS`.
- EC-3: Header `{"alg":"ES256","typ":"vc+jwt","cty":"vc","kid":"…","kid":"…"}` (duplicate) → `INVALID_HEADER`.
- EC-4: Header with `typ` `JWT` or `vc+ld+jwt` → `INVALID_HEADER`.
- EC-5: Header with `alg` `none` and an empty signature part → `MALFORMED_JWS` (empty part); with a non-empty signature → `UNSUPPORTED_ALGORITHM`.
- EC-6: Payload with a UTF-8 BOM → PROJ-3 `INVALID_ENCODING`; payload wrapped as `{"vc": {…}}` → PROJ-4 `UNKNOWN_MEMBER`/`MISSING_MEMBER`.
- EC-7: Valid JWS, but the lookup knows the issuer only with another `kid` → `UNKNOWN_KEY`.
- EC-8: Valid JWS signed with the "wrong key" test pair, lookup returns the right key → `INVALID_SIGNATURE`.
- EC-9: Signature with R = 0 or S = n → `INVALID_SIGNATURE`.
- EC-10: Payload with `credentialStatus` and E4 declared → signature verified, then `UNSUPPORTED_EXTENSION` (PROJ-4).
- EC-11: The same credential signed with the low-S and the high-S form of the same signature → both verify.
- EC-12: JWS bytes of exactly 16 MiB → processed; 16 MiB + 1 → `RESOURCE_LIMIT`.

## Technical Requirements (optional)
- Follows `docs/stack.md`: ES256 with the JDK's crypto only, no JOSE library at runtime; Nimbus in test scope only.
- Uses the PROJ-3 reader, PROJ-4 credential model and PROJ-5 JCS; does not reimplement them.
- Test keys and Appendix A keys: [off-specification#17](https://github.com/open-fitness-framework/off-specification/issues/17); if the specification publishes official test keys before this feature is built, the factory asks in its issue.

## Open Questions
- [ ] _none_

## Product Decisions
- PROJ-6 verifies against a key lookup passed in; the lookup from a `TrustPolicy` and definition authorization are PROJ-8. Keeps PROJ-6 independent of PROJ-15 (2026-11-28).
- Validity window, subject, freshness and deduplication are evaluation steps (PROJ-9); PROJ-6 returns the authenticated credential, the original payload bytes and the key (2026-11-28).
- Signing writes header and payload as JCS and verifies its own signature before returning, so a misconfigured signer fails immediately (2026-11-28).
- Verification order: compact form, header, algorithm, payload, key, signature; strict header with exactly four members, `ES256` only, signature over the original bytes, 64-byte R‖S, high-S accepted (2026-11-28).
- Codes: `MALFORMED_JWS`, `INVALID_HEADER`, `UNSUPPORTED_ALGORITHM`, `INVALID_SIGNATURE` → `INVALID_SIGNATURE`; `UNKNOWN_KEY` → `UNTRUSTED_ISSUER` (2026-11-28).
- `Signer` returns raw 64-byte signatures; KMS/HSM adapters convert DER themselves. The software signer accepts JWK and PKCS#8 (2026-11-28).
- Two fixed test key pairs as test fixtures, marked TEST ONLY; Nimbus as independent cross-check in both directions (2026-11-28).
