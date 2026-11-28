package org.openfitnessframework.off.core.json;

/**
 * A JSON {@code true} or {@code false}.
 *
 * @param value the boolean value
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonBoolean(boolean value) implements JsonValue {

  /** The value {@code true}. */
  public static final JsonBoolean TRUE = new JsonBoolean(true);

  /** The value {@code false}. */
  public static final JsonBoolean FALSE = new JsonBoolean(false);

  @Override
  public String jsonType() {
    return "boolean";
  }
}
