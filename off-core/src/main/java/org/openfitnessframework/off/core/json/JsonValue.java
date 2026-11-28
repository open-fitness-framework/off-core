package org.openfitnessframework.off.core.json;

/**
 * A JSON value as read by {@link OffJson}: an object, array, string, number, boolean or null.
 *
 * <p>All implementations are immutable records.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public sealed interface JsonValue
    permits JsonObject, JsonArray, JsonString, JsonNumber, JsonBoolean, JsonNull {

  /**
   * Returns the name of the JSON type for messages: {@code object}, {@code array}, {@code string},
   * {@code number}, {@code boolean} or {@code null}.
   *
   * @return the JSON type name
   */
  String jsonType();
}
