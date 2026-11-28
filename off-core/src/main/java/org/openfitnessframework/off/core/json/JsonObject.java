package org.openfitnessframework.off.core.json;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

/**
 * A JSON object. Member names are unique; the members keep their document order.
 *
 * @param members the members by name, in document order
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonObject(Map<String, JsonValue> members) implements JsonValue {

  /** Creates an object from a copy of the members, keeping their iteration order. */
  public JsonObject {
    LinkedHashMap<String, JsonValue> copy = new LinkedHashMap<>();
    members.forEach((name, value) ->
        copy.put(JsonString.checked(name), Objects.requireNonNull(value, "member value")));
    members = Collections.unmodifiableMap(copy);
  }

  /**
   * Returns the value of a member.
   *
   * @param name the member name
   * @return the value, or empty if the object has no such member
   */
  public Optional<JsonValue> get(String name) {
    return Optional.ofNullable(members.get(name));
  }

  @Override
  public String jsonType() {
    return "object";
  }
}
