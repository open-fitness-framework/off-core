package org.openfitnessframework.off.core.jose;

import java.math.BigInteger;
import java.nio.charset.StandardCharsets;
import java.security.GeneralSecurityException;
import java.security.KeyFactory;
import java.security.PrivateKey;
import java.security.interfaces.ECPrivateKey;
import java.security.interfaces.ECPublicKey;
import java.security.spec.PKCS8EncodedKeySpec;
import java.util.Base64;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.jose.internal.Base64Url;
import org.openfitnessframework.off.core.jose.internal.P256;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;

/**
 * A {@link Signer} with a private P-256 key held in memory (OFF 0.3 §8.1).
 *
 * <p>For tests, development and simple producers; production producers usually sign through a KMS
 * or HSM with their own {@code Signer}. The key is given as a private JWK or as PKCS#8 (DER bytes
 * or PEM text). Every factory method checks that the key is a P-256 key with a scalar in 1 … n−1
 * and, for a JWK, that {@code d} matches {@code x} and {@code y}; otherwise it throws {@link
 * IllegalArgumentException}. Neither {@link #toString()} nor any exception message contains the
 * private key or the input text.
 *
 * <p>Instances are immutable and thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
 */
public final class SoftwareSigner implements Signer {

  private static final Set<String> REQUIRED = Set.of("kty", "crv", "x", "y", "d");
  private static final Set<String> OPTIONAL = Set.of("kid", "alg", "use");
  private static final String PEM_BEGIN = "-----BEGIN PRIVATE KEY-----";
  private static final String PEM_END = "-----END PRIVATE KEY-----";

  private final ECPrivateKey privateKey;
  private final P256PublicKey publicKey;

  private SoftwareSigner(BigInteger d, BigInteger @Nullable [] expected) {
    if (d.signum() <= 0 || d.compareTo(P256.N) >= 0) {
      throw new IllegalArgumentException("the private key d is not in 1 … n−1 of P-256");
    }
    BigInteger[] q = P256.multiplyGenerator(d);
    if (expected != null && !(q[0].equals(expected[0]) && q[1].equals(expected[1]))) {
      throw new IllegalArgumentException(
          "the private key d does not match the public key x and y, or (x, y) is not on P-256");
    }
    this.privateKey = P256.privateKey(d);
    this.publicKey =
        P256PublicKey.fromCoordinates(
            Base64Url.encode(P256.fixed(q[0])), Base64Url.encode(P256.fixed(q[1])));
  }

  /**
   * Creates a signer from a private JWK: an object with exactly {@code kty} {@code "EC"}, {@code
   * crv} {@code "P-256"}, {@code x}, {@code y} and {@code d} (base64url without padding, 32 bytes
   * each), optionally {@code kid} (a string), {@code alg} {@code "ES256"} and {@code use} {@code
   * "sig"}.
   *
   * @param jwk the JWK as JSON text
   * @return the signer
   * @throws IllegalArgumentException if the JWK is malformed, not a P-256 key, has other members,
   *     or {@code d} does not match {@code x}/{@code y}
   */
  public static SoftwareSigner fromJwk(String jwk) {
    Objects.requireNonNull(jwk, "jwk");
    Validation<JsonValue> tree = OffJson.parse(jwk.getBytes(StandardCharsets.UTF_8));
    if (!tree.isValid() || !(tree.value() instanceof JsonObject object)) {
      throw new IllegalArgumentException("the JWK is not a strict JSON object");
    }
    Map<String, JsonValue> members = object.members();
    for (String name : members.keySet()) {
      if (!REQUIRED.contains(name) && !OPTIONAL.contains(name)) {
        // the member name is not key material; the value is never shown
        throw new IllegalArgumentException("the JWK has the unsupported member \"" + name + "\"");
      }
    }
    for (String name : REQUIRED) {
      if (!(members.get(name) instanceof JsonString)) {
        throw new IllegalArgumentException(
            "the JWK member " + name + " is missing or not a string");
      }
    }
    expect(members, "kty", "EC", true);
    expect(members, "crv", "P-256", true);
    expect(members, "alg", "ES256", false);
    expect(members, "use", "sig", false);
    if (members.containsKey("kid") && !(members.get("kid") instanceof JsonString)) {
      throw new IllegalArgumentException("the JWK member kid is not a string");
    }
    BigInteger x = P256PublicKey.coordinate(text(members, "x"), "x");
    BigInteger y = P256PublicKey.coordinate(text(members, "y"), "y");
    byte[] d = Base64Url.decode(text(members, "d"));
    if (d == null || d.length != P256.FIELD_BYTES) {
      throw new IllegalArgumentException(
          "d must be base64url without padding encoding exactly 32 bytes");
    }
    return new SoftwareSigner(new BigInteger(1, d), new BigInteger[] {x, y});
  }

  /**
   * Creates a signer from a PKCS#8 {@code PrivateKeyInfo} of an EC key on P-256 (DER bytes).
   *
   * @param der the DER bytes; not modified
   * @return the signer
   * @throws IllegalArgumentException if the bytes are not PKCS#8 of a P-256 private key
   */
  public static SoftwareSigner fromPkcs8(byte[] der) {
    Objects.requireNonNull(der, "der");
    PrivateKey key;
    try {
      key = KeyFactory.getInstance("EC").generatePrivate(new PKCS8EncodedKeySpec(der.clone()));
    } catch (GeneralSecurityException | RuntimeException e) {
      // the cause is not attached: provider messages could quote the input
      throw new IllegalArgumentException("the bytes are not a PKCS#8 EC private key");
    }
    if (!(key instanceof ECPrivateKey ec) || !P256.isP256(ec.getParams())) {
      throw new IllegalArgumentException("the PKCS#8 key is not a P-256 key");
    }
    return new SoftwareSigner(ec.getS(), null);
  }

  /**
   * Creates a signer from a PEM text {@code -----BEGIN PRIVATE KEY----- … -----END PRIVATE
   * KEY-----} holding PKCS#8 of an EC key on P-256.
   *
   * @param pem the PEM text; whitespace around and inside the base64 body is ignored
   * @return the signer
   * @throws IllegalArgumentException if the text is not such a PEM block
   */
  public static SoftwareSigner fromPkcs8Pem(String pem) {
    Objects.requireNonNull(pem, "pem");
    String text = pem.strip();
    if (!text.startsWith(PEM_BEGIN) || !text.endsWith(PEM_END)) {
      throw new IllegalArgumentException(
          "the text is not a PEM block " + PEM_BEGIN + " … " + PEM_END);
    }
    String body =
        text.substring(PEM_BEGIN.length(), text.length() - PEM_END.length()).replaceAll("\\s", "");
    byte[] der;
    try {
      der = Base64.getDecoder().decode(body);
    } catch (IllegalArgumentException e) {
      throw new IllegalArgumentException("the PEM body is not base64");
    }
    return fromPkcs8(der);
  }

  private static void expect(
      Map<String, JsonValue> members, String name, String value, boolean required) {
    JsonValue member = members.get(name);
    if (member == null && !required) {
      return;
    }
    if (!(member instanceof JsonString s) || !s.value().equals(value)) {
      throw new IllegalArgumentException("the JWK member " + name + " must be \"" + value + "\"");
    }
  }

  private static String text(Map<String, JsonValue> members, String name) {
    return ((JsonString) Objects.requireNonNull(members.get(name))).value();
  }

  /**
   * Returns the public key.
   *
   * @return the P-256 public key
   */
  @Override
  public ECPublicKey publicKey() {
    return publicKey.toEcPublicKey();
  }

  /**
   * Returns the public key as validated key for a {@link KeyLookup}.
   *
   * @return the public key
   */
  public P256PublicKey p256PublicKey() {
    return publicKey;
  }

  /**
   * Signs bytes with ES256.
   *
   * @param signingInput the bytes to sign; not modified
   * @return the signature R‖S, 64 bytes
   */
  @Override
  public byte[] sign(byte[] signingInput) {
    return P256.sign(privateKey, Objects.requireNonNull(signingInput, "signingInput"));
  }

  /**
   * Describes the signer by its public key only.
   *
   * @return a text without the private key
   */
  @Override
  public String toString() {
    return "SoftwareSigner[ES256, P-256, x=" + publicKey.x() + ", y=" + publicKey.y() + "]";
  }
}
