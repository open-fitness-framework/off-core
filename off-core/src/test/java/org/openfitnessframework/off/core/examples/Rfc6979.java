package org.openfitnessframework.off.core.examples;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.Map;
import org.bouncycastle.asn1.x9.X9ECParameters;
import org.bouncycastle.crypto.digests.SHA256Digest;
import org.bouncycastle.crypto.ec.CustomNamedCurves;
import org.bouncycastle.crypto.params.ECDomainParameters;
import org.bouncycastle.crypto.params.ECPrivateKeyParameters;
import org.bouncycastle.crypto.signers.ECDSASigner;
import org.bouncycastle.crypto.signers.HMacDSAKCalculator;
import org.bouncycastle.math.ec.ECPoint;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Deterministic ES256 (RFC 6979) over the JCS form of a report credential, as the specification's
 * {@code build.py} signs the example reports (OFF 0.3 §8.1).
 *
 * <p>Uses BouncyCastle's low-level ECDSA signer with the HMAC-DRBG nonce of RFC 6979 §3.2; no JCA
 * provider is registered. Test scope only (PROJ-12 AC-5, AC-7).
 */
final class Rfc6979 {

  private static final X9ECParameters P256 = CustomNamedCurves.getByName("P-256");
  private static final ECDomainParameters DOMAIN =
      new ECDomainParameters(P256.getCurve(), P256.getG(), P256.getN(), P256.getH());

  private Rfc6979() {}

  /** A P-256 private key from a JWK with {@code d}, {@code x}, {@code y}. */
  record PrivateKey(BigInteger d, String x, String y) {

    /**
     * Reads a TEST ONLY private JWK and checks that {@code x} and {@code y} belong to {@code d}.
     */
    static PrivateKey ofJwk(JsonObject jwk) {
      if (!"EC".equals(string(jwk, "kty")) || !"P-256".equals(string(jwk, "crv"))) {
        throw new IllegalArgumentException("not a P-256 JWK");
      }
      BigInteger d = new BigInteger(1, Base64.getUrlDecoder().decode(string(jwk, "d")));
      PrivateKey key = new PrivateKey(d, string(jwk, "x"), string(jwk, "y"));
      ECPoint q = DOMAIN.getG().multiply(d).normalize();
      if (!coordinate(q.getAffineXCoord().toBigInteger()).equals(key.x())
          || !coordinate(q.getAffineYCoord().toBigInteger()).equals(key.y())) {
        throw new IllegalArgumentException("x and y do not belong to d");
      }
      return key;
    }
  }

  /**
   * Signs a credential: header {@code {"alg":"ES256","cty":"vc","kid":<kid>,"typ":"vc+jwt"}} and
   * payload as JCS, signature R‖S (64 bytes).
   */
  static byte[] signCredential(PrivateKey key, String kid, JsonValue credential) {
    Map<String, JsonValue> header = new LinkedHashMap<>();
    header.put("alg", new JsonString("ES256"));
    header.put("cty", new JsonString("vc"));
    header.put("kid", new JsonString(kid));
    header.put("typ", new JsonString("vc+jwt"));
    String signingInput =
        b64(Jcs.write(new JsonObject(header)).value()) + "." + b64(Jcs.write(credential).value());
    byte[] input = signingInput.getBytes(StandardCharsets.US_ASCII);
    return (signingInput + "." + b64(sign(key.d(), input))).getBytes(StandardCharsets.US_ASCII);
  }

  /** ECDSA P-256 with SHA-256 and the deterministic nonce of RFC 6979; R‖S, 32 bytes each. */
  static byte[] sign(BigInteger d, byte[] message) {
    SHA256Digest sha = new SHA256Digest();
    sha.update(message, 0, message.length);
    byte[] hash = new byte[sha.getDigestSize()];
    sha.doFinal(hash, 0);
    ECDSASigner signer = new ECDSASigner(new HMacDSAKCalculator(new SHA256Digest()));
    signer.init(true, new ECPrivateKeyParameters(d, DOMAIN));
    BigInteger[] rs = signer.generateSignature(hash);
    byte[] out = new byte[64];
    System.arraycopy(fixed(rs[0]), 0, out, 0, 32);
    System.arraycopy(fixed(rs[1]), 0, out, 32, 32);
    return out;
  }

  private static byte[] fixed(BigInteger value) {
    byte[] raw = value.toByteArray();
    byte[] out = new byte[32];
    int length = Math.min(raw.length, 32);
    System.arraycopy(raw, raw.length - length, out, 32 - length, length);
    return out;
  }

  private static String coordinate(BigInteger value) {
    return b64(fixed(value));
  }

  private static String b64(byte[] bytes) {
    return Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
  }

  private static String string(JsonObject object, String name) {
    if (object.members().get(name) instanceof JsonString s) {
      return s.value();
    }
    throw new IllegalArgumentException("missing string member " + name);
  }
}
