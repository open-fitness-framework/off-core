package org.openfitnessframework.off.core.json;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;

/**
 * Checks for integer-only JSON subtrees such as {@code parameters} and {@code details} (OFF 0.3
 * §4.1).
 *
 * <p>Interim behaviour until <a
 * href="https://github.com/open-fitness-framework/off-specification/issues/9">off-specification#9</a>
 * is decided: only plain integer notation is accepted ({@code 5}, {@code -12}, {@code 0}); {@code
 * 5.0}, {@code 5e0}, {@code 0.5e1} and {@code -0} are rejected.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public final class JsonNumbers {

  /** The largest integer allowed in JSON numbers of OFF objects: 2^53 − 1. */
  public static final long MAX_SAFE_INTEGER = 9_007_199_254_740_991L;

  /** The smallest integer allowed in JSON numbers of OFF objects: −(2^53 − 1). */
  public static final long MIN_SAFE_INTEGER = -MAX_SAFE_INTEGER;

  private JsonNumbers() {}

  /**
   * Checks that every number in a subtree is a plain integer within ±(2^53 − 1). Strings, booleans,
   * {@code null}, objects and arrays are not restricted.
   *
   * <p>Violation codes: {@code NOT_AN_INTEGER} (not plain integer notation), {@code
   * INTEGER_OUT_OF_RANGE} (outside the range); one per offending number, in document order.
   *
   * @param subtree the subtree, e.g. the value of {@code parameters}
   * @param pointer the JSON Pointer of the subtree in its document ({@code ""} if it is the root)
   * @return the unchanged subtree, or the violations
   */
  public static Validation<JsonValue> checkIntegerOnly(JsonValue subtree, String pointer) {
    List<Violation> violations = new ArrayList<>();
    collect(subtree, pointer, violations);
    return violations.isEmpty() ? Validation.valid(subtree) : Validation.invalid(violations);
  }

  /** Walks the subtree in document order with an explicit stack (no recursion). */
  private static void collect(JsonValue root, String rootPointer, List<Violation> out) {
    ArrayDeque<Map.Entry<String, JsonValue>> stack = new ArrayDeque<>();
    stack.push(Map.entry(rootPointer, root));
    while (!stack.isEmpty()) {
      Map.Entry<String, JsonValue> entry = stack.pop();
      String pointer = entry.getKey();
      switch (entry.getValue()) {
        case JsonNumber number -> {
          if (!number.isPlainInteger()) {
            out.add(
                new Violation(
                    ViolationCode.NOT_AN_INTEGER,
                    pointer,
                    "number " + number.text() + " is not in plain integer notation"));
          } else if (!number.isSafeInteger()) {
            out.add(
                new Violation(
                    ViolationCode.INTEGER_OUT_OF_RANGE,
                    pointer,
                    "integer "
                        + number.text()
                        + " is outside -9007199254740991..9007199254740991"));
          }
        }
        case JsonObject object -> {
          List<Map.Entry<String, JsonValue>> children = new ArrayList<>();
          object
              .members()
              .forEach((name, value) ->
                  children.add(Map.entry(JsonPointer.append(pointer, name), value)));
          for (int i = children.size() - 1; i >= 0; i--) {
            stack.push(children.get(i));
          }
        }
        case JsonArray array -> {
          for (int i = array.elements().size() - 1; i >= 0; i--) {
            stack.push(Map.entry(JsonPointer.append(pointer, i), array.elements().get(i)));
          }
        }
        case JsonString s -> {}
        case JsonBoolean b -> {}
        case JsonNull n -> {}
      }
    }
  }
}
