package org.openfitnessframework.off.core.definition.internal;

import static org.assertj.core.api.Assertions.assertThat;

import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;

class InternalChecksTest {

  static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  static JsonObject deep(int depth) {
    JsonObject o = new JsonObject(Map.of());
    for (int i = 0; i < depth; i++) {
      o = new JsonObject(Map.of("a", o));
    }
    return o;
  }

  static List<String> codes(List<Violation> violations) {
    return violations.stream().map(v -> v.code() + " " + v.pointer()).toList();
  }

  @Test
  @DisplayName("§7.1 AC-24: JSON Pointers resolve against objects and arrays (RFC 6901)")
  void pointers() {
    JsonValue tree = json("{\"a\": [1, {\"b/c\": {\"~d\": true}}], \"\": 2, \"e\": \"s\"}");
    assertThat(Pointers.exists(tree, "")).isTrue();
    assertThat(Pointers.exists(tree, "/a")).isTrue();
    assertThat(Pointers.exists(tree, "/a/0")).isTrue();
    assertThat(Pointers.exists(tree, "/a/1/b~1c/~0d")).isTrue();
    assertThat(Pointers.exists(tree, "/")).isTrue();
    assertThat(Pointers.resolve(tree, "/a/1/b~1c/~0d")).isEqualTo(json("true"));
    for (String missing :
        List.of(
            "a",
            "/x",
            "/a/2",
            "/a/-1",
            "/a/01",
            "/a/",
            "/a/x",
            "/a/1234567890",
            "/e/0",
            "/a/1/b~2c",
            "/a/1/b~",
            "/a/0/x")) {
      assertThat(Pointers.exists(tree, missing)).as(missing).isFalse();
    }
  }

  @Test
  @DisplayName("§7.1 AC-28: too deep schemas and instances → RESOURCE_LIMIT, never an exception")
  void tooDeep() {
    int depth = JsonLimits.DEFAULTS.maxDepth() + 2;
    assertThat(codes(CompiledSchema.compile(deep(depth), "/s").violations()))
        .containsExactly("RESOURCE_LIMIT /s");
    CompiledSchema schema = CompiledSchema.compile((JsonObject) json("{}"), "").value();
    assertThat(codes(schema.validate(deep(depth), "/parameters")))
        .containsExactly("RESOURCE_LIMIT /parameters");
  }

  @Test
  @DisplayName("§7.1 AC-10: schema errors carry the instance pointer, array indexes included")
  void arrayPointers() {
    CompiledSchema schema =
        CompiledSchema.compile(
                (JsonObject)
                    json(
                        "{\"properties\": {\"list\": {\"type\": \"array\", \"items\":"
                            + " {\"type\": \"string\"}}}}"),
                "")
            .value();
    List<Violation> violations =
        schema.validate((JsonObject) json("{\"list\": [\"a\", 1, \"b\", 2]}"), "/parameters");
    assertThat(codes(violations))
        .containsExactly(
            "SCHEMA_VIOLATION /parameters/list/1", "SCHEMA_VIOLATION /parameters/list/3");
    assertThat(violations.get(0).message()).contains("type").contains("schema location");
  }

  @Test
  @DisplayName("§7.1 AC-4: a schema networknt cannot compile → INVALID_SCHEMA, never an exception")
  void notCompilable() {
    Validation<CompiledSchema> result =
        CompiledSchema.compile((JsonObject) json("{\"pattern\": \"[\"}"), "/s");
    assertThat(codes(result.violations())).containsExactly("INVALID_SCHEMA /s");
  }

  @Test
  @DisplayName(
      "§7.1 AC-4: a fragment $ref resolved against a nested $id → UNRESOLVABLE_SCHEMA_REFERENCE")
  void nestedId() {
    Validation<CompiledSchema> result =
        CompiledSchema.compile(
            (JsonObject)
                json(
                    "{\"$defs\": {\"y\": {\"type\": \"string\"}}, \"properties\": {\"p\":"
                        + " {\"$id\": \"https://n.example.org/s\", \"properties\": {\"q\":"
                        + " {\"$ref\": \"#/$defs/y\"}}}}}"),
            "/s");
    assertThat(codes(result.violations())).containsExactly("UNRESOLVABLE_SCHEMA_REFERENCE /s");
  }

  @Test
  @DisplayName(
      "§7.1 AC-10: a $ref cycle that never descends → SCHEMA_VIOLATION, never an exception")
  void refCycle() {
    CompiledSchema schema =
        CompiledSchema.compile(
                (JsonObject) json("{\"properties\": {\"q\": {\"$ref\": \"#/properties/q\"}}}"), "")
            .value();
    assertThat(schema.validate((JsonObject) json("{}"), "/parameters")).isEmpty();
    assertThat(codes(schema.validate((JsonObject) json("{\"q\": 1}"), "/parameters")))
        .containsExactly("SCHEMA_VIOLATION /parameters");
  }
}
