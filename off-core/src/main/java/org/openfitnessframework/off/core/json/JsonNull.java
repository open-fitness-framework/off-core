package org.openfitnessframework.off.core.json;

/**
 * The JSON {@code null}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonNull() implements JsonValue {

  /** The JSON {@code null}. */
  public static final JsonNull INSTANCE = new JsonNull();

  @Override
  public String jsonType() {
    return "null";
  }
}
