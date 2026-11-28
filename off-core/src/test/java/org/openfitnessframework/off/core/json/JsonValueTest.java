package org.openfitnessframework.off.core.json;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class JsonValueTest {

  @Test
  @DisplayName("§4.1 AC-36: the tree is immutable and keeps member order")
  void immutableTree() {
    LinkedHashMap<String, JsonValue> members = new LinkedHashMap<>();
    members.put("b", JsonNull.INSTANCE);
    members.put("a", JsonBoolean.TRUE);
    JsonObject object = new JsonObject(members);
    members.put("c", JsonBoolean.FALSE);
    assertThat(object.members().keySet()).containsExactly("b", "a");
    assertThatThrownBy(() -> object.members().put("x", JsonNull.INSTANCE))
        .isInstanceOf(UnsupportedOperationException.class);
    List<JsonValue> elements = new ArrayList<>(List.of(new JsonString("x")));
    JsonArray array = new JsonArray(elements);
    elements.clear();
    assertThat(array.elements()).containsExactly(new JsonString("x"));
  }

  @Test
  @DisplayName("§4.1: JSON type names")
  void jsonTypes() {
    assertThat(new JsonObject(Map.of()).jsonType()).isEqualTo("object");
    assertThat(new JsonArray(List.of()).jsonType()).isEqualTo("array");
    assertThat(new JsonString("").jsonType()).isEqualTo("string");
    assertThat(new JsonNumber("1").jsonType()).isEqualTo("number");
    assertThat(JsonBoolean.TRUE.jsonType()).isEqualTo("boolean");
    assertThat(JsonNull.INSTANCE.jsonType()).isEqualTo("null");
  }

  @Test
  @DisplayName("§4.1 AC-8: strings with lone surrogates cannot be constructed")
  void loneSurrogate() {
    assertThat(new JsonString("😀").value()).isEqualTo("😀");
    assertThatThrownBy(() -> new JsonString("\uD800")).isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JsonString("a\uDC00"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JsonString("\uD800a"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new JsonObject(Map.of("\uD800", JsonNull.INSTANCE)))
        .isInstanceOf(IllegalArgumentException.class);
  }

  @ParameterizedTest(name = "§4.1: {0} is not a JSON number literal")
  @ValueSource(strings = {"", "-", "01", "+1", "1.", ".5", "1e", "1e+", "NaN", "1 ", "0x1", "a"})
  void invalidNumbers(String text) {
    assertThatThrownBy(() -> new JsonNumber(text)).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§4.1: number value, plain integer and safe integer")
  void numbers() {
    assertThat(new JsonNumber("1.50E+3").bigDecimalValue()).isEqualTo(new BigDecimal("1.50E+3"));
    assertThat(new JsonNumber("-12").isPlainInteger()).isTrue();
    assertThat(new JsonNumber("0").isPlainInteger()).isTrue();
    assertThat(new JsonNumber("-0").isPlainInteger()).isFalse();
    assertThat(new JsonNumber("5.0").isPlainInteger()).isFalse();
    assertThat(new JsonNumber("5e0").isPlainInteger()).isFalse();
    assertThat(new JsonNumber("5E0").isSafeInteger()).isFalse();
    assertThat(new JsonNumber("9007199254740991").isSafeInteger()).isTrue();
    assertThat(new JsonNumber("-9007199254740991").isSafeInteger()).isTrue();
    assertThat(new JsonNumber("9007199254740992").isSafeInteger()).isFalse();
    assertThat(new JsonNumber("-9007199254740992").isSafeInteger()).isFalse();
    assertThat(new JsonNumber("12345678901234567").isSafeInteger()).isFalse();
  }

  @Test
  @DisplayName("§4.1: JSON Pointer escaping (RFC 6901)")
  void pointers() {
    assertThat(JsonPointer.append("", "a")).isEqualTo("/a");
    assertThat(JsonPointer.append("/a", "b/c~d")).isEqualTo("/a/b~1c~0d");
    assertThat(JsonPointer.append("/a", 3)).isEqualTo("/a/3");
    assertThat(JsonPointer.append("", "")).isEqualTo("/");
    assertThat(JsonPointer.escape("~1")).isEqualTo("~01");
  }
}
