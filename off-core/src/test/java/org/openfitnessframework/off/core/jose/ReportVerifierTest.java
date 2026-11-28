package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.openfitnessframework.off.core.jose.JoseFixtures.*;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Optional;
import java.util.Random;
import java.util.concurrent.atomic.AtomicInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.jose.internal.P256;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

class ReportVerifierTest {

  /** A lookup that counts its calls. */
  static final class CountingLookup implements KeyLookup {
    final AtomicInteger calls = new AtomicInteger();
    final KeyLookup delegate;

    CountingLookup(KeyLookup delegate) {
      this.delegate = delegate;
    }

    @Override
    public Optional<P256PublicKey> find(String issuer, String kid, String alg) {
      calls.incrementAndGet();
      return delegate.find(issuer, kid, alg);
    }
  }

  static Validation<VerifiedReport> verify(byte[] jws) {
    return ReportVerifier.verify(jws, lookup());
  }

  static String a2Text() {
    return new String(a2Bytes(), StandardCharsets.UTF_8);
  }

  static List<String> codes(Validation<?> result) {
    return result.violations().stream().map(v -> v.code().name()).toList();
  }

  // ------------------------------------------------------------------ AC-11, AC-21

  @Test
  @DisplayName("§8.1 AC-11 / AC-21: a valid JWS gives credential, original payload bytes and key")
  void validJws() {
    byte[] jws = signedA2();
    Validation<VerifiedReport> result = verify(jws);
    assertThat(result.isValid()).as(result.violations().toString()).isTrue();
    VerifiedReport report = result.value();
    byte[] decoded = unb64(parts(jws)[1]);
    assertThat(report.payloadBytes()).isEqualTo(decoded);
    assertThat(report.credential()).isEqualTo(FitnessReportCredential.read(decoded).value());
    assertThat(report.key()).isEqualTo(signer().p256PublicKey());
    assertThat(report.kid()).isEqualTo(KID);
    // defensive copies
    report.payloadBytes()[0] = 'X';
    assertThat(report.payloadBytes()).isEqualTo(decoded);
    assertThat(report).isEqualTo(verify(jws).value()).hasSameHashCodeAs(verify(jws).value());
    assertThat(report).isNotEqualTo("x");
    assertThat(report.toString()).contains(a2().id()).contains(KID);
  }

  @Test
  @DisplayName("§8.1 AC-11: verification never throws for random or truncated input")
  void neverThrows() {
    byte[] jws = signedA2();
    Random random = new Random(42);
    List<byte[]> inputs = new ArrayList<>();
    inputs.add(new byte[0]);
    for (int i = 0; i < jws.length; i += 97) {
      inputs.add(Arrays.copyOf(jws, i));
    }
    for (int i = 0; i < 300; i++) {
      byte[] mutated = jws.clone();
      mutated[random.nextInt(mutated.length)] = (byte) random.nextInt(256);
      inputs.add(mutated);
      byte[] noise = new byte[random.nextInt(200)];
      random.nextBytes(noise);
      inputs.add(noise);
    }
    for (byte[] input : inputs) {
      assertThatCode(
              () -> {
                Validation<VerifiedReport> r = verify(input);
                assertThat(r.isValid() || !r.violations().isEmpty()).isTrue();
              })
          .doesNotThrowAnyException();
    }
  }

  // ------------------------------------------------------------------ AC-12, EC-12

  @Test
  @DisplayName("§4.1 / §8.1 AC-12 / EC-12: 16 MiB + 1 bytes is RESOURCE_LIMIT, 16 MiB is processed")
  void documentLimit() {
    byte[] exactly = new byte[16 * 1024 * 1024];
    Arrays.fill(exactly, (byte) 'A');
    assertOnly(verify(exactly), ViolationCode.MALFORMED_JWS);
    byte[] above = new byte[16 * 1024 * 1024 + 1];
    Arrays.fill(above, (byte) 'A');
    assertOnly(verify(above), ViolationCode.RESOURCE_LIMIT);
  }

  @Test
  @DisplayName("§4.1 / §8.1 AC-12: the size check uses the caller's limit and runs before decoding")
  void customLimit() {
    byte[] jws = signedA2();
    JsonLimits limits = JsonLimits.DEFAULTS.withMaxDocumentBytes(jws.length);
    assertThat(ReportVerifier.verify(jws, lookup(), limits).isValid()).isTrue();
    CountingLookup lookup = new CountingLookup(lookup());
    assertOnly(
        ReportVerifier.verify(jws, lookup, limits.withMaxDocumentBytes(jws.length - 1)),
        ViolationCode.RESOURCE_LIMIT);
    assertThat(lookup.calls).hasValue(0);
  }

  // ------------------------------------------------------------------ AC-13, EC-1, EC-2

  static List<String> malformed() {
    String[] p = parts(signedA2());
    return List.of(
        p[0] + "." + p[1],
        p[0] + "." + p[1] + "." + p[2] + "." + p[2],
        p[0] + "." + p[1] + "." + p[2] + ".",
        p[0] + "." + p[1] + ".",
        "." + p[1] + "." + p[2],
        p[0] + ".." + p[2],
        "..",
        "",
        p[0] + "=." + p[1] + "." + p[2],
        p[0] + "." + p[1] + "." + p[2] + "==",
        p[0] + " ." + p[1] + "." + p[2],
        p[0] + "." + p[1] + "\n." + p[2],
        p[0] + "." + p[1].replace('-', '+').replace('_', '/') + "+/." + p[2],
        p[0] + "." + p[1] + "." + p[2].substring(0, p[2].length() - 1) + "B",
        p[0] + "." + p[1] + "." + p[2] + "AAA",
        p[0] + "." + p[1] + "." + p[2] + "é");
  }

  @ParameterizedTest(name = "§8.1 AC-13 / EC-1 / EC-2: malformed compact form #{index}")
  @MethodSource("malformed")
  void malformedJws(String jws) {
    CountingLookup lookup = new CountingLookup(lookup());
    assertOnly(
        ReportVerifier.verify(jws.getBytes(StandardCharsets.UTF_8), lookup),
        ViolationCode.MALFORMED_JWS);
    assertThat(lookup.calls).hasValue(0);
  }

  /** Base64url of the bytes with the lowest unused bit of the last character set. */
  static String nonCanonical(byte[] bytes) {
    String alphabet = "ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz0123456789-_";
    String text = b64(bytes);
    assertThat(text.length() % 4).isNotZero();
    char last = text.charAt(text.length() - 1);
    return text.substring(0, text.length() - 1) + alphabet.charAt(alphabet.indexOf(last) | 1);
  }

  static byte[] padTo1Mod3(byte[] bytes) {
    int extra = (4 - bytes.length % 3) % 3;
    byte[] out = Arrays.copyOf(bytes, bytes.length + extra);
    Arrays.fill(out, bytes.length, out.length, (byte) ' ');
    return out;
  }

  @Test
  @DisplayName("§8.1 AC-13: non-zero unused bits in the header or payload are MALFORMED_JWS")
  void nonCanonicalHeaderAndPayload() {
    byte[] header = padTo1Mod3(offHeader(KID).getBytes(StandardCharsets.UTF_8));
    byte[] payload = padTo1Mod3(a2Bytes());
    String sig = parts(signedA2())[2];
    assertThat(verify(ascii(b64(header) + "." + b64(payload) + "." + sig)).violations())
        .extracting(Violation::code)
        .containsExactly(ViolationCode.INVALID_SIGNATURE);
    assertOnly(
        verify(ascii(nonCanonical(header) + "." + b64(payload) + "." + sig)),
        ViolationCode.MALFORMED_JWS);
    assertOnly(
        verify(ascii(b64(header) + "." + nonCanonical(payload) + "." + sig)),
        ViolationCode.MALFORMED_JWS);
  }

  // ------------------------------------------------------------------ AC-14, EC-3, EC-4

  static List<String> invalidHeaders() {
    String kid = "\"kid\":\"" + KID + "\"";
    return List.of(
        "not json",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\",\"cty\":\"vc\"," + kid + "," + kid + "}",
        "[\"ES256\"]",
        "\"ES256\"",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\",\"cty\":\"vc\"}",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\"," + kid + "}",
        "{\"alg\":\"ES256\",\"cty\":\"vc\"," + kid + "}",
        "{\"typ\":\"vc+jwt\",\"cty\":\"vc\"," + kid + "}",
        "{\"alg\":\"ES256\",\"typ\":\"JWT\",\"cty\":\"vc\"," + kid + "}",
        "{\"alg\":\"ES256\",\"typ\":\"vc+ld+jwt\",\"cty\":\"vc\"," + kid + "}",
        "{\"alg\":\"ES256\",\"typ\":\"VC+JWT\",\"cty\":\"vc\"," + kid + "}",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\",\"cty\":\"VC\"," + kid + "}",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\",\"cty\":\"vc\",\"kid\":\"key-1\"}",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\",\"cty\":\"vc\",\"kid\":\"http://validator.example/k\"}",
        "{\"alg\":\"ES256\",\"typ\":\"vc+jwt\",\"cty\":\"vc\",\"kid\":1}",
        "{\"alg\":256,\"typ\":\"vc+jwt\",\"cty\":\"vc\"," + kid + "}",
        "{\"alg\":\"ES256\",\"typ\":null,\"cty\":\"vc\"," + kid + "}",
        "{\"alg\":\"none\",\"typ\":\"vc+jwt\",\"cty\":\"vc\"," + kid + ",\"b64\":false}");
  }

  @ParameterizedTest(name = "§8.1 AC-14 / EC-3 / EC-4: invalid header #{index}")
  @MethodSource("invalidHeaders")
  void invalidHeader(String header) {
    CountingLookup lookup = new CountingLookup(lookup());
    assertOnly(ReportVerifier.verify(jws(header, a2Bytes()), lookup), ViolationCode.INVALID_HEADER);
    assertThat(lookup.calls).hasValue(0);
  }

  @ParameterizedTest(name = "§8.1 AC-14: additional header member \"{0}\" is rejected")
  @ValueSource(strings = {"jwk", "jku", "x5u", "x5c", "x5t", "crit", "b64", "zip", "iss", "exp"})
  void additionalHeaderMember(String member) {
    String header =
        offHeader(KID).substring(0, offHeader(KID).length() - 1) + ",\"" + member + "\":\"x\"}";
    assertOnly(verify(jws(header, a2Bytes())), ViolationCode.INVALID_HEADER);
  }

  @Test
  @DisplayName("§8.1 AC-14: header member order and whitespace are not checked")
  void headerOrderAndWhitespace() {
    String header =
        "{ \"typ\" : \"vc+jwt\",\n \"kid\": \"" + KID + "\", \"cty\":\"vc\", \"alg\":\"ES256\" }";
    Validation<VerifiedReport> result = verify(jws(header, a2Bytes()));
    assertThat(result.isValid()).as(result.violations().toString()).isTrue();
  }

  // ------------------------------------------------------------------ AC-15, EC-5

  @ParameterizedTest(name = "§8.1 AC-15: alg \"{0}\" is UNSUPPORTED_ALGORITHM, lookup not called")
  @ValueSource(
      strings = {"none", "HS256", "RS256", "ES384", "ES512", "PS256", "EdDSA", "es256", ""})
  void unsupportedAlgorithm(String alg) {
    String header =
        "{\"alg\":\"" + alg + "\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"vc+jwt\"}";
    CountingLookup lookup = new CountingLookup(lookup());
    assertOnly(
        ReportVerifier.verify(jws(header, a2Bytes()), lookup), ViolationCode.UNSUPPORTED_ALGORITHM);
    assertThat(lookup.calls).hasValue(0);
  }

  @Test
  @DisplayName("§8.1 EC-5: alg none with an empty signature is MALFORMED_JWS")
  void algNoneEmptySignature() {
    String header = "{\"alg\":\"none\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"vc+jwt\"}";
    assertOnly(
        verify(ascii(b64(header) + "." + b64(a2Bytes()) + ".")), ViolationCode.MALFORMED_JWS);
  }

  // ------------------------------------------------------------------ AC-16, EC-6

  @Test
  @DisplayName("§8.1 AC-16: a valid payload that is not JCS is accepted")
  void nonJcsPayload() {
    Validation<VerifiedReport> result = verify(jws(offHeader(KID), a2Bytes()));
    assertThat(result.isValid()).as(result.violations().toString()).isTrue();
    assertThat(result.value().payloadBytes()).isEqualTo(a2Bytes());
    assertThat(result.value().credential()).isEqualTo(a2());
  }

  @Test
  @DisplayName("§4.1 / §8.1 AC-16: duplicate members in the payload; lookup not called")
  void duplicateMemberPayload() {
    String payload = a2Text().replaceFirst("\\{", "{\"id\": \"https://x.example/r\",");
    CountingLookup lookup = new CountingLookup(lookup());
    Validation<VerifiedReport> result =
        ReportVerifier.verify(
            jws(offHeader(KID), payload.getBytes(StandardCharsets.UTF_8)), lookup);
    assertThat(codes(result)).containsExactly("DUPLICATE_MEMBER");
    assertThat(result.violations().getFirst().pointer()).isEqualTo("/id");
    assertThat(lookup.calls).hasValue(0);
  }

  @Test
  @DisplayName("§4.1 / §8.1 AC-16 / EC-6: invalid UTF-8 and a BOM are INVALID_ENCODING")
  void invalidEncodingPayload() {
    byte[] bom = new byte[a2Bytes().length + 3];
    bom[0] = (byte) 0xEF;
    bom[1] = (byte) 0xBB;
    bom[2] = (byte) 0xBF;
    System.arraycopy(a2Bytes(), 0, bom, 3, a2Bytes().length);
    byte[] invalid = a2Bytes().clone();
    invalid[invalid.length / 2] = (byte) 0xFF;
    for (byte[] payload : List.of(bom, invalid)) {
      CountingLookup lookup = new CountingLookup(lookup());
      Validation<VerifiedReport> result =
          ReportVerifier.verify(jws(offHeader(KID), payload), lookup);
      assertThat(codes(result)).containsExactly("INVALID_ENCODING");
      assertThat(lookup.calls).hasValue(0);
    }
  }

  @Test
  @DisplayName("§6.1 / §8.1 AC-16 / EC-6: a vc wrapper is rejected; lookup not called")
  void vcWrapper() {
    String payload = "{\"vc\":" + a2Text() + "}";
    CountingLookup lookup = new CountingLookup(lookup());
    Validation<VerifiedReport> result =
        ReportVerifier.verify(
            jws(offHeader(KID), payload.getBytes(StandardCharsets.UTF_8)), lookup);
    assertThat(codes(result)).contains("UNKNOWN_MEMBER", "MISSING_MEMBER");
    assertThat(result.violations()).extracting(Violation::pointer).contains("/vc", "");
    assertThat(lookup.calls).hasValue(0);
  }

  @ParameterizedTest(name = "§6.1 / §8.1 AC-16: JWT claim \"{0}\" in the payload is UNKNOWN_MEMBER")
  @ValueSource(strings = {"iss", "exp", "nbf", "iat", "sub", "jti"})
  void jwtClaims(String claim) {
    String payload = a2Text().replaceFirst("\\{", "{\"" + claim + "\": 1,");
    CountingLookup lookup = new CountingLookup(lookup());
    Validation<VerifiedReport> result =
        ReportVerifier.verify(
            jws(offHeader(KID), payload.getBytes(StandardCharsets.UTF_8)), lookup);
    assertThat(result.violations())
        .extracting(v -> v.code() + " " + v.pointer())
        .containsExactly("UNKNOWN_MEMBER /" + claim);
    // the issuer is readable: key and signature are still checked and pass
    assertThat(lookup.calls).hasValue(1);
  }

  @Test
  @DisplayName("§6.1 / §8.1 AC-16: a non-string issuer stops before the key lookup")
  void unreadableIssuer() {
    String payload =
        a2Text().replace("\"issuer\": \"https://validator.example/issuer\"", "\"issuer\": 7");
    CountingLookup lookup = new CountingLookup(lookup());
    Validation<VerifiedReport> result =
        ReportVerifier.verify(
            jws(offHeader(KID), payload.getBytes(StandardCharsets.UTF_8)), lookup);
    assertThat(codes(result)).containsExactly("WRONG_JSON_TYPE");
    assertThat(lookup.calls).hasValue(0);
    // a payload that is not an object
    assertThat(codes(verify(jws(offHeader(KID), "[1]".getBytes(StandardCharsets.UTF_8)))))
        .containsExactly("WRONG_JSON_TYPE");
  }

  // ------------------------------------------------------------------ AC-17, EC-7

  @Test
  @DisplayName("§8.1 AC-17: an issuer without a key is UNKNOWN_KEY")
  void unknownIssuer() {
    KeyLookup other = InMemoryKeyLookup.of("https://other.example", KID, signer().p256PublicKey());
    assertOnly(ReportVerifier.verify(signedA2(), other), ViolationCode.UNKNOWN_KEY);
    assertOnly(
        ReportVerifier.verify(signedA2(), (i, k, a) -> Optional.empty()),
        ViolationCode.UNKNOWN_KEY);
  }

  @Test
  @DisplayName("§8.1 AC-17 / EC-7: the issuer known only with another kid is UNKNOWN_KEY")
  void otherKid() {
    KeyLookup other = InMemoryKeyLookup.of(ISSUER, KID_2, signer().p256PublicKey());
    assertOnly(ReportVerifier.verify(signedA2(), other), ViolationCode.UNKNOWN_KEY);
  }

  @Test
  @DisplayName("§8.1 AC-17: the lookup is called with payload issuer, header kid and ES256")
  void lookupArguments() {
    List<String> seen = new ArrayList<>();
    ReportVerifier.verify(
        signedA2(),
        (issuer, kid, alg) -> {
          seen.add(issuer + " " + kid + " " + alg);
          return Optional.empty();
        });
    assertThat(seen).containsExactly(ISSUER + " " + KID + " ES256");
  }

  // ------------------------------------------------------------------ AC-18, EC-8, EC-9, EC-11

  @Test
  @DisplayName("§8.1 AC-18 / EC-8: a JWS signed with the wrong test key is INVALID_SIGNATURE")
  void wrongKey() {
    byte[] jws = ReportSigner.sign(a2(), KID, signer(2));
    assertOnly(verify(jws), ViolationCode.INVALID_SIGNATURE);
  }

  @Test
  @DisplayName("§8.1 AC-18: a DER signature or one of the wrong length is INVALID_SIGNATURE")
  void derSignature() throws Exception {
    byte[] jws = signedA2();
    byte[] raw = unb64(parts(jws)[2]);
    byte[] der = com.nimbusds.jose.crypto.impl.ECDSA.transcodeSignatureToDER(raw);
    assertOnly(verify(withSignature(jws, der)), ViolationCode.INVALID_SIGNATURE);
    assertOnly(verify(withSignature(jws, Arrays.copyOf(raw, 63))), ViolationCode.INVALID_SIGNATURE);
    assertOnly(verify(withSignature(jws, Arrays.copyOf(raw, 65))), ViolationCode.INVALID_SIGNATURE);
    assertOnly(verify(withSignature(jws, new byte[1])), ViolationCode.INVALID_SIGNATURE);
  }

  @Test
  @DisplayName("§8.1 AC-18 / EC-9: R = 0, S = 0, R = n and S = n are INVALID_SIGNATURE")
  void signatureRange() {
    byte[] jws = signedA2();
    byte[] raw = unb64(parts(jws)[2]);
    byte[] n = P256.fixed(P256.N);
    byte[] zero = new byte[32];
    for (int[] c : new int[][] {{0, 0}, {0, 1}, {1, 0}, {1, 1}}) {
      byte[] sig = raw.clone();
      System.arraycopy(c[1] == 0 ? zero : n, 0, sig, c[0] * 32, 32);
      assertOnly(verify(withSignature(jws, sig)), ViolationCode.INVALID_SIGNATURE);
    }
    byte[] tampered = raw.clone();
    tampered[10] ^= 1;
    assertOnly(verify(withSignature(jws, tampered)), ViolationCode.INVALID_SIGNATURE);
  }

  @Test
  @DisplayName("§8.1 AC-18 / EC-11: the low-S and the high-S form of a signature both verify")
  void lowAndHighS() {
    byte[] jws = signedA2();
    byte[] raw = unb64(parts(jws)[2]);
    byte[] high = highS(raw);
    assertThat(high).isNotEqualTo(raw);
    assertThat(verify(withSignature(jws, raw)).isValid()).isTrue();
    assertThat(verify(withSignature(jws, high)).isValid()).isTrue();
    assertThat(new BigInteger(1, Arrays.copyOfRange(high, 32, 64)))
        .isNotEqualTo(new BigInteger(1, Arrays.copyOfRange(raw, 32, 64)));
  }

  // ------------------------------------------------------------------ AC-19

  @Test
  @DisplayName("§6.1 / §8.1 AC-19: a payload reformatted after signing is INVALID_SIGNATURE")
  void reformattedPayload() {
    byte[] jws = signedA2();
    String[] p = parts(jws);
    // the pretty-printed A.2 file is the same credential in another format
    assertOnly(
        verify(ascii(p[0] + "." + b64(a2Bytes()) + "." + p[2])), ViolationCode.INVALID_SIGNATURE);
    String withSpace = " " + new String(unb64(p[1]), StandardCharsets.UTF_8);
    assertOnly(
        verify(ascii(p[0] + "." + b64(withSpace) + "." + p[2])), ViolationCode.INVALID_SIGNATURE);
  }

  @Test
  @DisplayName("§6.1 / §8.1 AC-19: a header re-encoded after signing is INVALID_SIGNATURE")
  void reencodedHeader() {
    byte[] jws = signedA2();
    String[] p = parts(jws);
    String reordered =
        "{\"typ\":\"vc+jwt\",\"kid\":\"" + KID + "\",\"cty\":\"vc\",\"alg\":\"ES256\"}";
    assertOnly(
        verify(ascii(b64(reordered) + "." + p[1] + "." + p[2])), ViolationCode.INVALID_SIGNATURE);
    String spaced = new String(unb64(p[0]), StandardCharsets.UTF_8) + " ";
    assertOnly(
        verify(ascii(b64(spaced) + "." + p[1] + "." + p[2])), ViolationCode.INVALID_SIGNATURE);
  }

  // ------------------------------------------------------------------ AC-20, EC-10

  @Test
  @DisplayName(
      "§8.1 AC-20: the header is checked before the algorithm, the algorithm before the payload")
  void orderHeaderAlgorithmPayload() {
    String badHeaderAndAlg =
        "{\"alg\":\"none\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"JWT\"}";
    assertOnly(
        verify(jws(badHeaderAndAlg, "{}".getBytes(StandardCharsets.UTF_8))),
        ViolationCode.INVALID_HEADER);
    String badAlg = "{\"alg\":\"HS256\",\"cty\":\"vc\",\"kid\":\"" + KID + "\",\"typ\":\"vc+jwt\"}";
    assertOnly(
        verify(jws(badAlg, "{}".getBytes(StandardCharsets.UTF_8))),
        ViolationCode.UNSUPPORTED_ALGORITHM);
  }

  @Test
  @DisplayName("§8.1 AC-20: the key is checked before the signature")
  void orderKeySignature() {
    byte[] jws = ReportSigner.sign(a2(), KID, signer(2));
    KeyLookup none = InMemoryKeyLookup.of(ISSUER, KID_2, signer().p256PublicKey());
    assertOnly(ReportVerifier.verify(jws, none), ViolationCode.UNKNOWN_KEY);
  }

  @Test
  @DisplayName("§8.1 AC-20: payload violations come first, then at most one key violation")
  void payloadThenKey() {
    String payload = a2Text().replaceFirst("\\{", "{\"exp\": 1, \"nbf\": 2,");
    KeyLookup none = (i, k, a) -> Optional.empty();
    Validation<VerifiedReport> result =
        ReportVerifier.verify(jws(offHeader(KID), payload.getBytes(StandardCharsets.UTF_8)), none);
    assertThat(codes(result)).containsExactly("UNKNOWN_MEMBER", "UNKNOWN_MEMBER", "UNKNOWN_KEY");
  }

  static byte[] e4Payload() {
    return a2Text()
        .replace(
            "\"specVersion\": \"0.3-draft\",",
            "\"specVersion\": \"0.3-draft\", \"requiredExtensions\": [\"" + Extensions.E4 + "\"],")
        .replace(
            "\"issuer\": \"https://validator.example/issuer\",",
            "\"issuer\": \"https://validator.example/issuer\", \"credentialStatus\": {\"type\": \"BitstringStatusListEntry\"},")
        .getBytes(StandardCharsets.UTF_8);
  }

  @Test
  @DisplayName(
      "§8.1 / §8.3 EC-10: credentialStatus with E4: signature verified, then UNSUPPORTED_EXTENSION")
  void credentialStatusWithE4() {
    byte[] jws = jws(offHeader(KID), e4Payload());
    Validation<VerifiedReport> result = verify(jws);
    assertThat(codes(result)).containsExactly("UNSUPPORTED_EXTENSION");
    byte[] forged = jws(b64(offHeader(KID)), b64(e4Payload()), signer(2));
    assertThat(codes(verify(forged))).containsExactly("UNSUPPORTED_EXTENSION", "INVALID_SIGNATURE");
  }

  // ------------------------------------------------------------------ AC-22

  @Test
  @DisplayName("§8.1 AC-22: the codes of PROJ-6 map to INVALID_SIGNATURE and UNTRUSTED_ISSUER")
  void codeMapping() {
    for (ViolationCode code :
        List.of(
            ViolationCode.MALFORMED_JWS,
            ViolationCode.INVALID_HEADER,
            ViolationCode.UNSUPPORTED_ALGORITHM,
            ViolationCode.INVALID_SIGNATURE)) {
      assertThat(code.specReasonCode()).contains("INVALID_SIGNATURE");
    }
    assertThat(ViolationCode.UNKNOWN_KEY.specReasonCode()).contains("UNTRUSTED_ISSUER");
    assertThat(ViolationCode.RESOURCE_LIMIT.specReasonCode()).contains("RESOURCE_LIMIT");
  }
}
