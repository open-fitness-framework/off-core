package org.openfitnessframework.off.core.canon;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * Canonical JSON output (JCS, RFC 8785) as required by OFF 0.3 §4.1.
 *
 * <p>The bytes are UTF-8 without BOM, without insignificant whitespace and without a trailing
 * newline; object members are sorted by their UTF-16 code units; strings use the minimal RFC 8785
 * escapes. Only numbers that are plain integers within −9007199254740991 … 9007199254740991 can be
 * written: all OFF numbers are such integers, and RFC 8785's floating point serialisation would
 * change other values silently. Any other number is reported as {@code NOT_CANONICALIZABLE} and no
 * bytes are produced.
 *
 * <p>The output does not depend on the JVM, the default locale or the time zone. All methods are
 * thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 * @see <a href="https://www.rfc-editor.org/rfc/rfc8785">RFC 8785</a>
 */
public final class Jcs {

  private static final char[] HEX = "0123456789abcdef".toCharArray();

  private Jcs() {}

  /**
   * Writes a JSON tree as JCS bytes.
   *
   * <p>Violation code: {@code NOT_CANONICALIZABLE} at the pointer of every number that is not a
   * plain integer within ±(2^53 − 1), e.g. {@code 0.1}, {@code 1.0}, {@code 1e3}, {@code -0} or
   * {@code 9007199254740992}, in document order.
   *
   * @param tree the JSON tree
   * @return a fresh array with the JCS bytes, or the violations
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
   */
  public static Validation<byte[]> write(JsonValue tree) {
    Objects.requireNonNull(tree, "tree");
    List<Violation> violations = new ArrayList<>();
    checkNumbers(tree, "", violations);
    if (!violations.isEmpty()) {
      return Validation.invalid(violations);
    }
    StringBuilder out = new StringBuilder();
    append(tree, out);
    return Validation.valid(out.toString().getBytes(StandardCharsets.UTF_8));
  }

  /**
   * Writes a model object as JCS bytes: the JCS bytes of its {@linkplain JsonConvertible#toJson()
   * JSON tree}. Reading the bytes with the model type's {@code read} gives an equal object.
   *
   * <p>Violation code: {@code NOT_CANONICALIZABLE} (see {@link #write(JsonValue)}).
   *
   * @param object the model object
   * @return a fresh array with the JCS bytes, or the violations
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
   */
  public static Validation<byte[]> write(JsonConvertible object) {
    return write(Objects.requireNonNull(object, "object").toJson());
  }

  /**
   * Compares two {@code parameters} objects as §4.1 defines it: they are equal exactly when their
   * JCS bytes are equal. Member order is insignificant; array order, string content and the
   * presence of a member are significant ({@code {}} is not equal to {@code {"a": null}}).
   *
   * @param a the first parameters object
   * @param b the second parameters object
   * @return {@code true} if the JCS bytes are equal
   * @throws IllegalArgumentException if either object contains a number that cannot be written as
   *     JCS; parameters of valid model objects never do (they are integer-only)
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
   */
  public static boolean parametersEqual(JsonObject a, JsonObject b) {
    return Arrays.equals(required(a, "a"), required(b, "b"));
  }

  private static byte[] required(JsonObject parameters, String name) {
    Validation<byte[]> bytes = write(Objects.requireNonNull(parameters, name));
    if (!bytes.isValid()) {
      throw new IllegalArgumentException(
          "parameters " + name + " cannot be written as JCS: " + bytes.violations());
    }
    return bytes.value();
  }

  /**
   * Producer helper: writes a JSON tree as JCS bytes and creates the {@code ArtifactRef} that pins
   * exactly these bytes.
   *
   * <p>Violation codes: {@code NOT_CANONICALIZABLE} (pointers into the tree); otherwise the codes
   * of {@link ArtifactRef#of} for an invalid {@code id} ({@code INVALID_URI} at {@code /id}).
   *
   * @param id the identifier of the artifact, an absolute URI
   * @param tree the JSON tree
   * @return the bytes with their reference, or the violations
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1,
   *     §4.3</a>
   */
  public static Validation<PinnedArtifact> pin(String id, JsonValue tree) {
    Objects.requireNonNull(id, "id");
    Validation<byte[]> bytes = write(tree);
    if (!bytes.isValid()) {
      return Validation.invalid(bytes.violations());
    }
    byte[] value = bytes.value();
    Validation<ArtifactRef> ref = ArtifactRef.of(id, Digests.sha256(value));
    return ref.map(r -> new PinnedArtifact(value, r));
  }

  /**
   * Producer helper: writes a model object as JCS bytes and creates the {@code ArtifactRef} that
   * pins exactly these bytes; see {@link #pin(String, JsonValue)}.
   *
   * @param id the identifier of the artifact, an absolute URI
   * @param object the model object
   * @return the bytes with their reference, or the violations
   * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1,
   *     §4.3</a>
   */
  public static Validation<PinnedArtifact> pin(String id, JsonConvertible object) {
    return pin(id, Objects.requireNonNull(object, "object").toJson());
  }

  // ---------------------------------------------------------------- implementation

  private static void checkNumbers(JsonValue node, String pointer, List<Violation> out) {
    switch (node) {
      case JsonNumber n -> {
        if (!n.isSafeInteger()) {
          out.add(
              new Violation(
                  ViolationCode.NOT_CANONICALIZABLE,
                  pointer,
                  "number "
                      + n.text()
                      + " is not a plain integer within ±(2^53 − 1) and cannot be written as JCS"));
        }
      }
      case JsonObject o -> {
        for (Map.Entry<String, JsonValue> e : o.members().entrySet()) {
          checkNumbers(e.getValue(), JsonPointer.append(pointer, e.getKey()), out);
        }
      }
      case JsonArray a -> {
        List<JsonValue> elements = a.elements();
        for (int i = 0; i < elements.size(); i++) {
          checkNumbers(elements.get(i), JsonPointer.append(pointer, i), out);
        }
      }
      case JsonString s -> {}
      case JsonBoolean b -> {}
      case JsonNull z -> {}
    }
  }

  private static void append(JsonValue node, StringBuilder out) {
    switch (node) {
      case JsonNull z -> out.append("null");
      case JsonBoolean b -> out.append(b.value() ? "true" : "false");
      // a safe integer: JSON grammar has no leading zeros and -0 was rejected
      case JsonNumber n -> out.append(n.text());
      case JsonString s -> appendString(s.value(), out);
      case JsonArray a -> {
        out.append('[');
        boolean first = true;
        for (JsonValue element : a.elements()) {
          if (!first) {
            out.append(',');
          }
          first = false;
          append(element, out);
        }
        out.append(']');
      }
      case JsonObject o -> {
        // String.compareTo compares UTF-16 code units, exactly the order of RFC 8785 §3.2.3
        List<String> names = new ArrayList<>(o.members().keySet());
        names.sort(null);
        out.append('{');
        boolean first = true;
        for (String name : names) {
          if (!first) {
            out.append(',');
          }
          first = false;
          appendString(name, out);
          out.append(':');
          append(Objects.requireNonNull(o.members().get(name)), out);
        }
        out.append('}');
      }
    }
  }

  /** RFC 8785 §3.2.2.2: the escapes of ECMAScript's JSON.stringify; no lone surrogates exist. */
  private static void appendString(String s, StringBuilder out) {
    out.append('"');
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      switch (c) {
        case '"' -> out.append("\\\"");
        case '\\' -> out.append("\\\\");
        case '\b' -> out.append("\\b");
        case '\f' -> out.append("\\f");
        case '\n' -> out.append("\\n");
        case '\r' -> out.append("\\r");
        case '\t' -> out.append("\\t");
        default -> {
          if (c < 0x20) {
            out.append("\\u00").append(HEX[c >> 4]).append(HEX[c & 0xf]);
          } else {
            out.append(c);
          }
        }
      }
    }
    out.append('"');
  }
}
