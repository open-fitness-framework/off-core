package org.openfitnessframework.off.core.jose;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.jose.JoseFixtures.*;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.KeyFactory;
import java.security.KeyPairGenerator;
import java.security.Signature;
import java.security.interfaces.ECPublicKey;
import java.security.spec.ECGenParameterSpec;
import java.security.spec.ECPrivateKeySpec;
import java.util.Base64;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.jose.internal.P256;

class SoftwareSignerTest {

  static final String X1 = "tDY5NpuD_SyaEAeVF-s-hpVtafsANDxg4cdkh32kGEg";
  static final String Y1 = "H-1UUJKIPjH8ygGsZR5YS1Yiqm_E3DhThwf-sZRlhYk";
  static final String D1 = "0TdhpDlkGnpvXDa_bGLO8PcJvWf7lorjzs0ypGAc6zU";
  static final String D2 = "v2OAjmLxj8OqPg_KFrbXwuzFJkCXGLQqLg31kctZmsk";

  static String jwkOf(String extra, String x, String y, String d) {
    return "{\"kty\":\"EC\",\"crv\":\"P-256\",\"x\":\""
        + x
        + "\",\"y\":\""
        + y
        + "\",\"d\":\""
        + d
        + "\""
        + extra
        + "}";
  }

  static byte[] pkcs8(String d) throws Exception {
    return KeyFactory.getInstance("EC")
        .generatePrivate(new ECPrivateKeySpec(new BigInteger(1, unb64(d)), P256.PARAMETERS))
        .getEncoded();
  }

  static boolean jdkVerifies(ECPublicKey key, byte[] data, byte[] sig) throws Exception {
    Signature v = Signature.getInstance("SHA256withECDSAinP1363Format");
    v.initVerify(key);
    v.update(data);
    return v.verify(sig);
  }

  @Test
  @DisplayName("§8.1 AC-7: the signer gives its P-256 public key and 64-byte R‖S signatures")
  void signsRawSignatures() throws Exception {
    SoftwareSigner signer = signer();
    byte[] data = "hello".getBytes(StandardCharsets.US_ASCII);
    byte[] sig = signer.sign(data);
    assertThat(sig).hasSize(64);
    assertThat(jdkVerifies(signer.publicKey(), data, sig)).isTrue();
    assertThat(signer.p256PublicKey().x()).isEqualTo(X1);
    assertThat(signer.p256PublicKey().y()).isEqualTo(Y1);
    assertThat(P256.isP256(signer.publicKey().getParams())).isTrue();
  }

  @Test
  @DisplayName("§8.1 AC-8: JWK with optional kid, alg and use is accepted")
  void jwkWithOptionalMembers() {
    SoftwareSigner signer =
        SoftwareSigner.fromJwk(
            jwkOf(",\"kid\":\"k\",\"alg\":\"ES256\",\"use\":\"sig\"", X1, Y1, D1));
    assertThat(signer.p256PublicKey()).isEqualTo(signer().p256PublicKey());
  }

  @Test
  @DisplayName("§8.1 AC-8: PKCS#8 DER and PEM give the same key as the JWK")
  void pkcs8DerAndPem() throws Exception {
    byte[] der = pkcs8(D1);
    SoftwareSigner fromDer = SoftwareSigner.fromPkcs8(der);
    assertThat(fromDer.p256PublicKey()).isEqualTo(signer().p256PublicKey());
    String pem =
        "\n-----BEGIN PRIVATE KEY-----\n"
            + Base64.getMimeEncoder(64, "\n".getBytes(StandardCharsets.US_ASCII))
                .encodeToString(der)
            + "\n-----END PRIVATE KEY-----\n";
    SoftwareSigner fromPem = SoftwareSigner.fromPkcs8Pem(pem);
    assertThat(fromPem.p256PublicKey()).isEqualTo(signer().p256PublicKey());
    byte[] data = {1, 2, 3};
    assertThat(jdkVerifies(fromPem.publicKey(), data, fromPem.sign(data))).isTrue();
  }

  static List<String> badJwks() {
    String badX = X1.substring(0, X1.length() - 1) + "A";
    return List.of(
        "",
        "[]",
        "{\"kty\":\"EC\"",
        jwkOf(",\"kty\":\"EC\"", X1, Y1, D1),
        jwkOf(",\"x5c\":[]", X1, Y1, D1),
        jwkOf(",\"alg\":\"ES384\"", X1, Y1, D1),
        jwkOf(",\"use\":\"enc\"", X1, Y1, D1),
        jwkOf(",\"kid\":1", X1, Y1, D1),
        jwkOf("", X1, Y1, D2),
        jwkOf("", badX, Y1, D1),
        jwkOf("", X1, Y1, "AAAA"),
        jwkOf("", X1, Y1, b64(new byte[32])),
        jwkOf("", X1, Y1, b64(P256.fixed(P256.N))),
        jwkOf("", X1, "short", D1),
        jwkOf("", X1 + "=", Y1, D1),
        "{\"kty\":\"RSA\",\"crv\":\"P-256\",\"x\":\""
            + X1
            + "\",\"y\":\""
            + Y1
            + "\",\"d\":\""
            + D1
            + "\"}",
        "{\"kty\":\"EC\",\"crv\":\"P-384\",\"x\":\""
            + X1
            + "\",\"y\":\""
            + Y1
            + "\",\"d\":\""
            + D1
            + "\"}",
        "{\"kty\":\"EC\",\"crv\":\"P-256\",\"x\":\"" + X1 + "\",\"y\":\"" + Y1 + "\"}",
        "{\"kty\":\"EC\",\"crv\":\"P-256\",\"x\":\"" + X1 + "\",\"y\":\"" + Y1 + "\",\"d\":5}");
  }

  @ParameterizedTest(name = "§8.1 AC-9 / AC-10: malformed or mismatching JWK #{index} is rejected")
  @MethodSource("badJwks")
  void badJwk(String jwk) {
    assertThatThrownBy(() -> SoftwareSigner.fromJwk(jwk))
        .isInstanceOf(IllegalArgumentException.class)
        .satisfies(e -> assertNoKeyMaterial(e))
        .hasNoCause();
  }

  @Test
  @DisplayName("§8.1 AC-9: a point that is not on the curve is rejected")
  void pointNotOnCurve() {
    String y = b64(P256.fixed(new BigInteger(1, unb64(Y1)).add(BigInteger.ONE)));
    assertThatThrownBy(() -> SoftwareSigner.fromJwk(jwkOf("", X1, y, D1)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§8.1 AC-9: PKCS#8 of a P-384 key, an RSA key or garbage is rejected")
  void badPkcs8() throws Exception {
    KeyPairGenerator ec = KeyPairGenerator.getInstance("EC");
    ec.initialize(new ECGenParameterSpec("secp384r1"));
    byte[] p384 = ec.generateKeyPair().getPrivate().getEncoded();
    KeyPairGenerator rsa = KeyPairGenerator.getInstance("RSA");
    rsa.initialize(2048);
    byte[] rsaKey = rsa.generateKeyPair().getPrivate().getEncoded();
    for (byte[] der : List.of(p384, rsaKey, new byte[0], new byte[] {0x30, 0x03, 1, 2, 3})) {
      assertThatThrownBy(() -> SoftwareSigner.fromPkcs8(der))
          .isInstanceOf(IllegalArgumentException.class)
          .hasNoCause();
    }
  }

  @ParameterizedTest(name = "§8.1 AC-9: malformed PEM #{index} is rejected")
  @ValueSource(
      strings = {
        "",
        "MIGHAgEAMBMGByqGSM49AgEGCCqGSM49AwEHBG0wawIBAQQg",
        "-----BEGIN EC PRIVATE KEY-----\nAAAA\n-----END EC PRIVATE KEY-----",
        "-----BEGIN PRIVATE KEY-----\n%%%%\n-----END PRIVATE KEY-----",
        "-----BEGIN PRIVATE KEY-----\nAAAA\n-----END PRIVATE KEY-----"
      })
  void badPem(String pem) {
    assertThatThrownBy(() -> SoftwareSigner.fromPkcs8Pem(pem))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§8.1 AC-10: toString shows only the public key, never d")
  void toStringWithoutPrivateKey() throws Exception {
    for (SoftwareSigner s :
        List.of(signer(), SoftwareSigner.fromPkcs8(pkcs8(D1)), SoftwareSigner.fromJwk(jwk(1)))) {
      assertThat(s.toString()).contains(X1).doesNotContain(D1);
      assertThat(s.toString()).doesNotContain(new BigInteger(1, unb64(D1)).toString());
      assertThat(s.toString()).doesNotContain(new BigInteger(1, unb64(D1)).toString(16));
    }
  }

  @Test
  @DisplayName("§8.1 AC-10: error messages for a mismatching JWK never contain d")
  void messagesWithoutPrivateKey() {
    assertThatThrownBy(() -> SoftwareSigner.fromJwk(jwkOf("", X1, Y1, D2)))
        .satisfies(SoftwareSignerTest::assertNoKeyMaterial);
    assertThatThrownBy(() -> SoftwareSigner.fromJwk(jwkOf(",\"x\":1", X1, Y1, D2)))
        .satisfies(SoftwareSignerTest::assertNoKeyMaterial);
  }

  static void assertNoKeyMaterial(Throwable e) {
    String message = String.valueOf(e.getMessage());
    for (String d : List.of(D1, D2)) {
      assertThat(message).doesNotContain(d);
      assertThat(message).doesNotContain(new BigInteger(1, unb64(d)).toString());
      assertThat(message).doesNotContain(new BigInteger(1, unb64(d)).toString(16));
    }
  }
}
