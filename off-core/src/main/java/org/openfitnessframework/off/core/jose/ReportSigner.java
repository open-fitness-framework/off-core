package org.openfitnessframework.off.core.jose;

import java.nio.charset.StandardCharsets;
import java.security.interfaces.ECPublicKey;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.jose.internal.Base64Url;
import org.openfitnessframework.off.core.jose.internal.P256;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.value.Uris;

/**
 * Signs fitness report credentials as ES256 JWS (OFF 0.3 §6.1, §8.1).
 *
 * <p>The result is a JWS Compact Serialization {@code base64url(header) "." base64url(payload) "."
 * base64url(signature)} without padding, as ASCII bytes. The protected header is exactly the JCS
 * bytes of {@code {"alg":"ES256","cty":"vc","kid":<kid>,"typ":"vc+jwt"}}; the payload is exactly
 * the JCS bytes of the credential, without {@code vc} wrapper and without JWT claims. Before the
 * JWS is returned, the signature is verified with the signer's own public key.
 *
 * <p>All methods are thread-safe if the {@link Signer} is.
 *
 * @see ReportVerifier
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.1, §8.1</a>
 */
public final class ReportSigner {

  /** The media type of a signed report credential (OFF 0.3 §8.1): {@value}. */
  public static final String MEDIA_TYPE = "application/vc+jwt";

  /** The JWS {@code typ} of a report credential: {@value}. */
  public static final String TYP = "vc+jwt";

  /** The JWS {@code cty} of a report credential: {@value}. */
  public static final String CTY = "vc";

  /** The only signature algorithm of the baseline binding: {@value}. */
  public static final String ALG = "ES256";

  private ReportSigner() {}

  /**
   * Signs a credential.
   *
   * @param credential the credential; its JCS bytes become the payload
   * @param kid the key ID for the protected header, an HTTPS URI
   * @param signer the signer
   * @return the JWS Compact Serialization as ASCII bytes
   * @throws IllegalArgumentException if {@code kid} is not an HTTPS URI (the signer is not called),
   *     or the credential cannot be written as JCS
   * @throws IllegalStateException if the signer's public key is not a P-256 key, or its signature
   *     is not 64 bytes R‖S that verify with that key (e.g. a DER signature or a different key)
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
   */
  public static byte[] sign(FitnessReportCredential credential, String kid, Signer signer) {
    Objects.requireNonNull(credential, "credential");
    Objects.requireNonNull(kid, "kid");
    Objects.requireNonNull(signer, "signer");
    Validation<String> https = Uris.checkHttps(kid, "");
    if (!https.isValid()) {
      throw new IllegalArgumentException(
          "kid must be an HTTPS URI: " + https.violations().getFirst().message());
    }
    byte[] header = jcs(header(kid), "protected header");
    byte[] payload = jcs(credential.toJson(), "credential");
    String signingInput = Base64Url.encode(header) + "." + Base64Url.encode(payload);
    byte[] input = signingInput.getBytes(StandardCharsets.US_ASCII);

    ECPublicKey publicKey = signer.publicKey();
    P256PublicKey key;
    try {
      key = P256PublicKey.of(Objects.requireNonNull(publicKey, "signer.publicKey()"));
    } catch (IllegalArgumentException e) {
      throw new IllegalStateException("the signer's public key is not a P-256 key", e);
    }
    byte[] signature = signer.sign(input.clone());
    if (signature == null || signature.length != P256.SIGNATURE_BYTES) {
      throw new IllegalStateException(
          "the signer returned "
              + (signature == null ? "no signature" : signature.length + " bytes")
              + "; ES256 needs exactly 64 bytes R‖S (not DER)");
    }
    if (!P256.verify(key.toEcPublicKey(), input, signature)) {
      throw new IllegalStateException(
          "the signer's signature does not verify with its own public key"
              + " (wrong key, or not R‖S)");
    }
    return (signingInput + "." + Base64Url.encode(signature)).getBytes(StandardCharsets.US_ASCII);
  }

  private static JsonObject header(String kid) {
    Map<String, JsonValue> members = new LinkedHashMap<>();
    members.put("alg", new JsonString(ALG));
    members.put("cty", new JsonString(CTY));
    members.put("kid", new JsonString(kid));
    members.put("typ", new JsonString(TYP));
    return new JsonObject(members);
  }

  private static byte[] jcs(JsonValue tree, String what) {
    Validation<byte[]> bytes = Jcs.write(tree);
    if (!bytes.isValid()) {
      throw new IllegalArgumentException(
          "the " + what + " cannot be written as JCS: " + bytes.violations());
    }
    return bytes.value();
  }
}
