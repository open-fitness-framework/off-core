package org.openfitnessframework.off.core.jose;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.jose.internal.Base64Url;
import org.openfitnessframework.off.core.jose.internal.P256;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.value.Uris;

/**
 * Strict verification of signed report credentials (OFF 0.3 §8.1, §6.1).
 *
 * <p>Checks the JWS bytes in this order and never throws for invalid input:
 *
 * <ol>
 *   <li><b>Size</b>: more bytes than {@link JsonLimits#maxDocumentBytes()} (16 MiB by default) →
 *       {@code RESOURCE_LIMIT}, before anything is decoded.
 *   <li><b>Compact form</b>: exactly three non-empty parts separated by {@code .}, each canonical
 *       base64url without padding or whitespace → else {@code MALFORMED_JWS}.
 *   <li><b>Header</b>: strict JSON (§4.1), an object with exactly the string members {@code alg},
 *       {@code typ}, {@code cty} and {@code kid}; {@code typ} {@code vc+jwt}, {@code cty} {@code
 *       vc}, {@code kid} an HTTPS URI → else {@code INVALID_HEADER}. Every other member ({@code
 *       jwk}, {@code jku}, {@code x5u}, {@code x5c}, {@code crit}, {@code b64}, …) is rejected.
 *       Member order and whitespace are not checked.
 *   <li><b>Algorithm</b>: {@code alg} exactly {@code ES256} → else {@code UNSUPPORTED_ALGORITHM};
 *       the key lookup is not called.
 *   <li><b>Payload</b>: read as {@link FitnessReportCredential} with the PROJ-3 reader and PROJ-4
 *       checks; all their violations are returned with pointers into the payload. If the payload is
 *       not a JSON object with a string {@code issuer}, verification ends here and the key lookup
 *       is not called.
 *   <li><b>Key</b>: {@link KeyLookup#find}({@code issuer}, {@code kid}, {@code ES256}); no key →
 *       {@code UNKNOWN_KEY}. A key in the report or header is never used.
 *   <li><b>Signature</b>: exactly 64 bytes R‖S with R and S in 1 … n−1 that verify with ES256 over
 *       the original bytes {@code header-b64 "." payload-b64} → else {@code INVALID_SIGNATURE}.
 *       Nothing is re-serialised or canonicalised; high-S signatures are accepted.
 * </ol>
 *
 * <p>A failing size, compact form, header, algorithm, key or signature step ends verification with
 * exactly one violation at pointer {@code ""}. Payload violations do not stop the key and signature
 * steps when the {@code issuer} is readable; at most one key or signature violation follows them,
 * so a payload problem such as an unsupported extension is reported together with the result of the
 * signature check.
 *
 * <p>Code mapping to the reason codes of the specification: {@code MALFORMED_JWS}, {@code
 * INVALID_HEADER}, {@code UNSUPPORTED_ALGORITHM} and {@code INVALID_SIGNATURE} → {@code
 * INVALID_SIGNATURE}; {@code UNKNOWN_KEY} → {@code UNTRUSTED_ISSUER}; {@code RESOURCE_LIMIT} →
 * {@code RESOURCE_LIMIT}; the PROJ-3/PROJ-4 payload codes as documented in {@link ViolationCode}.
 *
 * <p>All methods are thread-safe if the {@link KeyLookup} is. No network, file system or clock is
 * used.
 *
 * @see ReportSigner
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
 */
public final class ReportVerifier {

  private static final Set<String> HEADER_MEMBERS = Set.of("alg", "typ", "cty", "kid");

  private ReportVerifier() {}

  /**
   * Verifies JWS bytes with the {@link JsonLimits#DEFAULTS default limits}.
   *
   * @param jws the JWS Compact Serialization bytes; not modified
   * @param lookup the key lookup
   * @return the verified report, or the violations
   */
  public static Validation<VerifiedReport> verify(byte[] jws, KeyLookup lookup) {
    return verify(jws, lookup, JsonLimits.DEFAULTS);
  }

  /**
   * Verifies JWS bytes with caller-defined limits; {@link JsonLimits#maxDocumentBytes()} limits the
   * whole JWS, and all limits apply to the header and the payload.
   *
   * @param jws the JWS Compact Serialization bytes; not modified
   * @param lookup the key lookup
   * @param limits the reader limits
   * @return the verified report, or the violations
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §8.1</a>
   */
  public static Validation<VerifiedReport> verify(byte[] jws, KeyLookup lookup, JsonLimits limits) {
    Objects.requireNonNull(jws, "jws");
    Objects.requireNonNull(lookup, "lookup");
    Objects.requireNonNull(limits, "limits");

    // 1. size
    if (jws.length > limits.maxDocumentBytes()) {
      return fail(
          ViolationCode.RESOURCE_LIMIT,
          "the JWS has "
              + jws.length
              + " bytes, more than the limit of "
              + limits.maxDocumentBytes());
    }

    // 2. compact form
    int first = indexOf(jws, 0);
    int second = first < 0 ? -1 : indexOf(jws, first + 1);
    if (first < 0 || second < 0 || indexOf(jws, second + 1) >= 0) {
      return fail(
          ViolationCode.MALFORMED_JWS, "a JWS must have exactly three parts separated by '.'");
    }
    if (first == 0 || second == first + 1 || second == jws.length - 1) {
      return fail(ViolationCode.MALFORMED_JWS, "a part of the JWS is empty");
    }
    byte[] header = Base64Url.decode(jws, 0, first);
    byte[] payload = Base64Url.decode(jws, first + 1, second);
    byte[] signature = Base64Url.decode(jws, second + 1, jws.length);
    if (header == null || payload == null || signature == null) {
      return fail(
          ViolationCode.MALFORMED_JWS,
          "the "
              + (header == null ? "header" : payload == null ? "payload" : "signature")
              + " part is not canonical base64url without padding");
    }

    // 3. header
    Validation<JsonValue> headerTree = OffJson.parse(header, limits);
    if (!headerTree.isValid()) {
      return fail(
          ViolationCode.INVALID_HEADER,
          "the protected header is not strict JSON: "
              + headerTree.violations().getFirst().code()
              + " "
              + headerTree.violations().getFirst().message());
    }
    String headerProblem = headerProblem(headerTree.value());
    if (headerProblem != null) {
      return fail(ViolationCode.INVALID_HEADER, headerProblem);
    }
    Map<String, JsonValue> members = ((JsonObject) headerTree.value()).members();
    String alg = string(members, "alg");
    String kid = string(members, "kid");

    // 4. algorithm
    if (!alg.equals(ReportSigner.ALG)) {
      return fail(
          ViolationCode.UNSUPPORTED_ALGORITHM, "alg must be exactly ES256, found \"" + alg + "\"");
    }

    // 5. payload
    Validation<FitnessReportCredential> credential = FitnessReportCredential.read(payload, limits);
    String issuer = credential.isValid() ? credential.value().issuer() : issuer(payload, limits);
    List<Violation> violations = new ArrayList<>(credential.violations());
    if (issuer == null) {
      return Validation.invalid(violations);
    }

    // 6. key
    Optional<P256PublicKey> key = lookup.find(issuer, kid, ReportSigner.ALG);
    if (key.isEmpty()) {
      violations.add(
          new Violation(
              ViolationCode.UNKNOWN_KEY,
              "",
              "no ES256 key \"" + kid + "\" is known for issuer \"" + issuer + "\""));
      return Validation.invalid(violations);
    }

    // 7. signature over the original bytes
    byte[] signingInput = Arrays.copyOfRange(jws, 0, second);
    if (!P256.verify(key.get().toEcPublicKey(), signingInput, signature)) {
      violations.add(
          new Violation(
              ViolationCode.INVALID_SIGNATURE,
              "",
              signature.length != P256.SIGNATURE_BYTES
                  ? "the signature has "
                      + signature.length
                      + " bytes; ES256 needs exactly 64 bytes R‖S"
                  : P256.inRange(signature)
                      ? "the ES256 signature does not verify over the original header and payload"
                      : "R or S of the signature is not in 1 … n−1"));
      return Validation.invalid(violations);
    }
    if (!violations.isEmpty()) {
      return Validation.invalid(violations);
    }
    return Validation.valid(new VerifiedReport(credential.value(), payload, key.get(), kid));
  }

  private static Validation<VerifiedReport> fail(ViolationCode code, String message) {
    return Validation.invalid(new Violation(code, "", message));
  }

  private static int indexOf(byte[] bytes, int from) {
    for (int i = from; i < bytes.length; i++) {
      if (bytes[i] == '.') {
        return i;
      }
    }
    return -1;
  }

  private static @Nullable String headerProblem(JsonValue tree) {
    if (!(tree instanceof JsonObject object)) {
      return "the protected header is not a JSON object";
    }
    Map<String, JsonValue> members = object.members();
    for (String name : members.keySet()) {
      if (!HEADER_MEMBERS.contains(name)) {
        return "the protected header must not contain \"" + name + "\"";
      }
    }
    for (String name : List.of("alg", "typ", "cty", "kid")) {
      if (!members.containsKey(name)) {
        return "the protected header has no " + name;
      }
      if (!(members.get(name) instanceof JsonString)) {
        return "the header member " + name + " must be a string";
      }
    }
    if (!string(members, "typ").equals(ReportSigner.TYP)) {
      return "typ must be exactly vc+jwt, found \"" + string(members, "typ") + "\"";
    }
    if (!string(members, "cty").equals(ReportSigner.CTY)) {
      return "cty must be exactly vc, found \"" + string(members, "cty") + "\"";
    }
    Validation<String> kid = Uris.checkHttps(string(members, "kid"), "");
    if (!kid.isValid()) {
      return "kid must be an HTTPS URI: " + kid.violations().getFirst().message();
    }
    return null;
  }

  private static String string(Map<String, JsonValue> members, String name) {
    return ((JsonString) Objects.requireNonNull(members.get(name))).value();
  }

  /** The issuer of an invalid payload, if it is a JSON object with a string {@code issuer}. */
  private static @Nullable String issuer(byte[] payload, JsonLimits limits) {
    Validation<JsonValue> tree = OffJson.parse(payload, limits);
    if (tree.isValid()
        && tree.value() instanceof JsonObject o
        && o.members().get("issuer") instanceof JsonString s) {
      return s.value();
    }
    return null;
  }
}
