package org.openfitnessframework.off.core.json;

import java.util.List;

/**
 * A JSON array.
 *
 * @param elements the elements in document order
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonArray(List<JsonValue> elements) implements JsonValue {

  /** Creates an array from a copy of the elements. */
  public JsonArray {
    elements = List.copyOf(elements);
  }

  @Override
  public String jsonType() {
    return "array";
  }
}
