package org.openfitnessframework.off.core.model.internal;

import java.math.BigInteger;
import java.util.Base64;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.Extensions;
import org.openfitnessframework.off.core.model.KeyAlgorithm;
import org.openfitnessframework.off.core.model.PublicKeyJwk;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.model.TrustedIssuer;
import org.openfitnessframework.off.core.model.TrustedKey;

/**
 * Structural checks of trust policies (§8.2), including the public P-256 JWK of each key.
 *
 * <p>The example keys of the specification are not on the curve (<a
 * href="https://github.com/open-fitness-framework/off-specification/issues/17">off-specification#17</a>);
 * the curve check is applied anyway, as decided for PROJ-15.
 */
public final class PolicyReader {

  /** The field prime p of P-256 (SEC 2, secp256r1). */
  private static final BigInteger P =
      new BigInteger("ffffffff00000001000000000000000000000000ffffffffffffffffffffffff", 16);

  /** The curve coefficient b of P-256 (a = −3). */
  private static final BigInteger B =
      new BigInteger("5ac635d8aa3a93e7b3ebbd55769886bc651d06b0cc53b0f63bce3c3e27d2604b", 16);

  private static final BigInteger THREE = BigInteger.valueOf(3);
  private static final int COORDINATE_BYTES = 32;

  private PolicyReader() {}

  /**
   * Reads a trust policy (§8.2).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the policy, or {@code null}
   */
  public static @Nullable TrustPolicy readPolicy(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o,
        pointer,
        List.of("specVersion", "type", "id", "version", "trustedIssuers"),
        List.of(
            "allowedMethods",
            "maxAssessmentAgeSeconds",
            "allowedCoverage",
            "evidenceAccess",
            "requiredExtensions",
            "allowNoCredentialStatus",
            "maxStatusAgeSeconds"));
    Set<String> declared = ReportReader.declared(o);
    r.header(o, pointer, "TrustPolicy");
    String id = r.absoluteUri(o, pointer, "id");
    String version = r.nonEmptyString(o, pointer, "version");
    List<TrustedIssuer> issuers =
        r.list(o, pointer, "trustedIssuers", true, false, PolicyReader::readIssuer);
    uniqueIssuersAndKeys(r, o, pointer);
    ProfileReader.Constraints c = ProfileReader.constraints(r, o, pointer, declared);
    List<String> requiredExtensions = r.extensionDeclarations(o, pointer, false);
    for (String member : List.of("allowNoCredentialStatus", "maxStatusAgeSeconds")) {
      // §8.3: extension E4 fields are not validated further
      if (o.members().containsKey(member) && !declared.contains(Extensions.E4)) {
        r.undeclared(ReportReader.at(pointer, member), member, Extensions.E4);
      }
    }
    return r.ok(start)
        ? new TrustPolicy(
            Objects.requireNonNull(id),
            Objects.requireNonNull(version),
            Objects.requireNonNull(issuers),
            c.allowedMethods(),
            c.maxAssessmentAgeSeconds(),
            c.allowedCoverage(),
            c.evidenceAccess(),
            requiredExtensions)
        : null;
  }

  /** Reports a repeated {@code issuer} and a key {@code id} repeated anywhere in the policy. */
  private static void uniqueIssuersAndKeys(ReportReader r, JsonObject o, String pointer) {
    if (!(o.members().get("trustedIssuers") instanceof JsonArray entries)) {
      return;
    }
    String entriesPointer = ReportReader.at(pointer, "trustedIssuers");
    Set<String> issuers = new HashSet<>();
    Set<String> keyIds = new HashSet<>();
    for (int i = 0; i < entries.elements().size(); i++) {
      if (!(entries.elements().get(i) instanceof JsonObject entry)) {
        continue;
      }
      String entryPointer = JsonPointer.append(entriesPointer, i);
      if (entry.members().get("issuer") instanceof JsonString issuer
          && !issuers.add(issuer.value())) {
        r.add(
            ViolationCode.DUPLICATE_ENTRY,
            ReportReader.at(entryPointer, "issuer"),
            "issuer \"" + issuer.value() + "\" has two entries in the policy");
      }
      if (!(entry.members().get("keys") instanceof JsonArray keys)) {
        continue;
      }
      for (int j = 0; j < keys.elements().size(); j++) {
        if (keys.elements().get(j) instanceof JsonObject key
            && key.members().get("id") instanceof JsonString keyId
            && !keyIds.add(keyId.value())) {
          r.add(
              ViolationCode.DUPLICATE_ENTRY,
              ReportReader.at(JsonPointer.append(ReportReader.at(entryPointer, "keys"), j), "id"),
              "key ID \"" + keyId.value() + "\" occurs twice in the policy");
        }
      }
    }
  }

  /**
   * Reads a trusted-issuer entry (§8.2).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the entry, or {@code null}
   */
  public static @Nullable TrustedIssuer readIssuer(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("issuer", "keys", "allowedDefinitions"), ReportReader.NONE);
    String issuer = r.httpsUri(o, pointer, "issuer", true);
    List<TrustedKey> keys = r.list(o, pointer, "keys", true, false, PolicyReader::readKey);
    List<ArtifactRef> allowedDefinitions =
        r.list(o, pointer, "allowedDefinitions", true, true, ReportReader::readArtifactRef);
    return r.ok(start)
        ? new TrustedIssuer(
            Objects.requireNonNull(issuer),
            Objects.requireNonNull(keys),
            Objects.requireNonNull(allowedDefinitions))
        : null;
  }

  /**
   * Reads a trusted key (§8.2).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the key, or {@code null}
   */
  public static @Nullable TrustedKey readKey(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, List.of("id", "algorithm", "key"), ReportReader.NONE);
    String id = r.httpsUri(o, pointer, "id", true);
    KeyAlgorithm algorithm =
        r.enumValue(o, pointer, "algorithm", KeyAlgorithm::fromSpecName, "ES256");
    PublicKeyJwk key = r.child(o, pointer, "key", PolicyReader::readJwk);
    return r.ok(start)
        ? new TrustedKey(
            Objects.requireNonNull(id),
            Objects.requireNonNull(algorithm),
            Objects.requireNonNull(key))
        : null;
  }

  /**
   * Reads a public P-256 JWK (§8.2).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the key, or {@code null}
   */
  public static @Nullable PublicKeyJwk readJwk(ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    if (o.members().containsKey("d")) {
      r.add(
          ViolationCode.INVALID_KEY,
          ReportReader.at(pointer, "d"),
          "the key contains the private component d; a private key must never be part of a"
              + " trust policy");
    }
    JsonValue kty = o.members().get("kty");
    if (kty instanceof JsonString s && !s.value().equals("EC")) {
      // not an EC key at all: none of the other member rules apply
      r.add(
          ViolationCode.INVALID_KEY,
          ReportReader.at(pointer, "kty"),
          "kty must be EC, found \"" + s.value() + "\"");
      return null;
    }
    r.members(o, pointer, List.of("kty", "crv", "x", "y"), List.of("d"));
    r.string(o, pointer, "kty");
    String crv = r.string(o, pointer, "crv");
    if (crv != null && !crv.equals("P-256")) {
      r.add(
          ViolationCode.INVALID_KEY,
          ReportReader.at(pointer, "crv"),
          "crv must be P-256, found \"" + crv + "\"");
      return null;
    }
    byte[] x = coordinate(r, o, pointer, "x");
    byte[] y = coordinate(r, o, pointer, "y");
    if (x != null && y != null && !onCurve(new BigInteger(1, x), new BigInteger(1, y))) {
      r.add(ViolationCode.INVALID_KEY, pointer, "the point (x, y) is not on the P-256 curve");
    }
    return r.ok(start)
        ? new PublicKeyJwk(
            Objects.requireNonNull(r.string(o, pointer, "x")),
            Objects.requireNonNull(r.string(o, pointer, "y")))
        : null;
  }

  /** Decodes a coordinate: canonical base64url without padding of exactly 32 bytes. */
  private static byte @Nullable [] coordinate(
      ReportReader r, JsonObject o, String pointer, String name) {
    String s = r.string(o, pointer, name);
    if (s == null) {
      return null;
    }
    byte[] bytes = decode(s);
    if (bytes == null || bytes.length != COORDINATE_BYTES) {
      r.add(
          ViolationCode.INVALID_KEY,
          ReportReader.at(pointer, name),
          name + " must be base64url without padding encoding exactly 32 bytes");
      return null;
    }
    return bytes;
  }

  /** Decodes strict base64url without padding; {@code null} if the text is not canonical. */
  private static byte @Nullable [] decode(String s) {
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      boolean ok =
          (c >= 'A' && c <= 'Z')
              || (c >= 'a' && c <= 'z')
              || (c >= '0' && c <= '9')
              || c == '-'
              || c == '_';
      if (!ok) {
        return null;
      }
    }
    byte[] bytes;
    try {
      bytes = Base64.getUrlDecoder().decode(s);
    } catch (IllegalArgumentException e) {
      return null;
    }
    String canonical = Base64.getUrlEncoder().withoutPadding().encodeToString(bytes);
    return canonical.equals(s) ? bytes : null;
  }

  /** Tells whether (x, y) is an affine point of P-256: x, y &lt; p and y² = x³ − 3x + b (mod p). */
  static boolean onCurve(BigInteger x, BigInteger y) {
    if (x.compareTo(P) >= 0 || y.compareTo(P) >= 0) {
      return false;
    }
    BigInteger left = y.multiply(y).mod(P);
    BigInteger right = x.pow(3).subtract(THREE.multiply(x)).add(B).mod(P);
    return left.equals(right);
  }
}
