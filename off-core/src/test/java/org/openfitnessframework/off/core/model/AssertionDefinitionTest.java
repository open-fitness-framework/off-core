package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.ViolationCode.*;
import static org.openfitnessframework.off.core.model.Fixtures.assertViolations;
import static org.openfitnessframework.off.core.model.Fixtures.json;
import static org.openfitnessframework.off.core.model.Fixtures.v;
import static org.openfitnessframework.off.core.model.Fixtures.with;
import static org.openfitnessframework.off.core.model.Fixtures.without;

import java.io.IOException;
import java.net.Proxy;
import java.net.ProxySelector;
import java.net.SocketAddress;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.ValueType;

class AssertionDefinitionTest {

  private static final String KM = "http://qudt.org/vocab/unit/KiloM";
  private static final String M = "http://qudt.org/vocab/unit/M";

  /** A measurement definition with every optional member. */
  static JsonObject measurement() {
    return (JsonObject)
        json(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\","
                + " \"id\": \"https://defs.example.org/off/road-length/1.0\", \"version\": \"1.0\","
                + " \"kind\": \"measurement\", \"name\": \"Road length\","
                + " \"assessedProperty\": \"Total length of the road network.\","
                + " \"parameterSchema\": {\"$schema\": \"https://json-schema.org/draft/2020-12/schema\","
                + " \"type\": \"object\", \"required\": [\"class\"],"
                + " \"properties\": {\"class\": {\"type\": \"string\", \"minLength\": 1}},"
                + " \"additionalProperties\": false},"
                + " \"interpretation\": \"Sum of all segment lengths.\","
                + " \"indeterminateCases\": [\"No segments.\"],"
                + " \"valueType\": \"decimal\", \"unit\": \""
                + KM
                + "\","
                + " \"range\": {\"minimum\": \"0\", \"maximum\": \"100000.5\"},"
                + " \"requiredDetails\": {\"segments\": \"Number of segments.\", \"crs\": \"CRS used.\"},"
                + " \"dependencies\": [{\"id\": \"https://schemas.example.org/roads/1\", \"digest\":"
                + " {\"algorithm\": \"sha-256\", \"value\":"
                + " \"8c7d89a497a7ec7fb81ce027b07bd0d9d5776c9e28f279322454345e74d3b51d\"}}],"
                + " \"dimension\": \"http://www.w3.org/ns/dqv#accuracy\"}");
  }

  /** A minimal test definition. */
  static JsonObject test() {
    return (JsonObject)
        json(
            "{\"specVersion\": \"0.3-draft\", \"type\": \"AssertionDefinition\","
                + " \"id\": \"https://defs.example.org/off/schema-conformity/1.0\", \"version\": \"1.0\","
                + " \"kind\": \"test\", \"name\": \"Schema conformity\","
                + " \"assessedProperty\": \"Conformity to a schema.\", \"parameterSchema\": {},"
                + " \"interpretation\": \"Passed if every feature validates.\","
                + " \"indeterminateCases\": []}");
  }

  private static void assertDefinition(JsonValue definition, String... expected) {
    assertViolations(AssertionDefinition.read(definition), expected);
  }

  private static JsonValue integerMeasurement() {
    JsonValue d = without(measurement(), "/range");
    d = with(d, "/valueType", "\"integer\"");
    return d;
  }

  @Test
  @DisplayName("§7.1 AC-1 AC-3: test and measurement definitions are valid and round-trip")
  void valid() {
    for (JsonObject d : List.of(measurement(), test())) {
      Validation<AssertionDefinition> r = AssertionDefinition.read(d);
      assertThat(r.violations()).isEmpty();
      assertThat(r.value().toJson()).isEqualTo(d);
    }
    AssertionDefinition m = AssertionDefinition.read(measurement()).value();
    assertThat(m.kind()).isEqualTo(RecordKind.MEASUREMENT);
    assertThat(m.valueType()).isEqualTo(ValueType.DECIMAL);
    assertThat(Objects.requireNonNull(m.requiredDetails()).keySet())
        .containsExactly("segments", "crs");
    AssertionDefinition t = AssertionDefinition.read(test()).value();
    assertThat(t.valueType()).isNull();
    assertThat(t.toJson().members()).doesNotContainKeys("valueType", "unit", "range");
    byte[] bytes = "{\"type\": \"AssertionDefinition\"}".getBytes(StandardCharsets.UTF_8);
    assertThat(Fixtures.codes(AssertionDefinition.read(bytes))).hasSize(9);
    assertViolations(AssertionDefinition.read(new byte[] {'{'}), v(JSON_SYNTAX, ""));
  }

  @Test
  @DisplayName("§7.1 AC-2: the builder gives the same object and the same violations as reading")
  void builder() {
    AssertionDefinition m = AssertionDefinition.read(measurement()).value();
    Validation<AssertionDefinition> built =
        AssertionDefinition.builder()
            .id(m.id())
            .version(m.version())
            .kind(m.kind())
            .name(m.name())
            .assessedProperty(m.assessedProperty())
            .parameterSchema(m.parameterSchema())
            .interpretation(m.interpretation())
            .indeterminateCases(m.indeterminateCases())
            .valueType(m.valueType())
            .unit(m.unit())
            .range(m.range())
            .requiredDetails(m.requiredDetails())
            .dependencies(m.dependencies())
            .dimension(m.dimension())
            .build();
    assertThat(built.value()).isEqualTo(m);
    assertThat(built.value().toJson()).isEqualTo(measurement());
    Map<String, String> details = new LinkedHashMap<>();
    details.put("b", "x");
    details.put("a", "y");
    assertThat(
            AssertionDefinition.builder()
                .id(m.id())
                .version(m.version())
                .kind(RecordKind.TEST)
                .name(m.name())
                .assessedProperty(m.assessedProperty())
                .parameterSchema(m.parameterSchema())
                .interpretation(m.interpretation())
                .indeterminateCases(List.of())
                .requiredDetails(details)
                .build()
                .value()
                .requiredDetails())
        .containsExactly(Map.entry("b", "x"), Map.entry("a", "y"));
    assertViolations(
        AssertionDefinition.builder()
            .id(m.id())
            .version(m.version())
            .kind(RecordKind.TEST)
            .name(m.name())
            .assessedProperty(m.assessedProperty())
            .parameterSchema(m.parameterSchema())
            .interpretation(m.interpretation())
            .indeterminateCases(List.of())
            .valueType(ValueType.BOOLEAN)
            .build(),
        v(DEFINITION_FORM_MISMATCH, "/valueType"));
    assertThatThrownBy(() ->
            new AssertionDefinition(
                m.id(),
                m.version(),
                RecordKind.MEASUREMENT,
                m.name(),
                m.assessedProperty(),
                m.parameterSchema(),
                m.interpretation(),
                List.of(),
                null,
                null,
                null,
                null,
                null,
                null))
        .isInstanceOf(IllegalArgumentException.class);
    ValueRange range = Objects.requireNonNull(m.range());
    assertThat(ValueRange.of(range.minimum(), range.maximum()).value()).isEqualTo(range);
    assertThat(ValueRange.read(range.toJson()).value()).isEqualTo(range);
  }

  @Test
  @DisplayName("§7.1 AC-5: specVersion and type are exact")
  void header() {
    assertDefinition(with(test(), "/type", "\"FitnessProfile\""), v(INVALID_ENUM_VALUE, "/type"));
    assertDefinition(
        with(test(), "/specVersion", "\"0.3-DRAFT\""), v(SPEC_VERSION_MISMATCH, "/specVersion"));
    assertDefinition(with(test(), "/type", "1"), v(WRONG_JSON_TYPE, "/type"));
  }

  @Test
  @DisplayName("§7.1 AC-15: identity, descriptive members, kind and indeterminateCases")
  void members() {
    assertDefinition(with(test(), "/id", "\"defs/x\""), v(INVALID_URI, "/id"));
    for (String name : List.of("version", "name", "assessedProperty", "interpretation")) {
      assertDefinition(with(test(), "/" + name, "\"\""), v(INVALID_VALUE, "/" + name));
      assertDefinition(without(test(), "/" + name), v(MISSING_MEMBER, ""));
    }
    assertDefinition(with(test(), "/kind", "\"metric\""), v(INVALID_ENUM_VALUE, "/kind"));
    assertDefinition(
        with(test(), "/indeterminateCases", "\"none\""), v(WRONG_JSON_TYPE, "/indeterminateCases"));
    assertDefinition(
        with(test(), "/indeterminateCases", "[\"a\", 1]"),
        v(WRONG_JSON_TYPE, "/indeterminateCases/1"));
    assertDefinition(with(test(), "/indeterminateCases", "[\"a\", \"a\"]"));
    assertDefinition(with(test(), "/coverage", "{}"), v(UNKNOWN_MEMBER, "/coverage"));
    // an invalid kind: present members are checked, the form is not
    assertDefinition(
        with(with(test(), "/kind", "\"x\""), "/valueType", "\"boolean\""),
        v(INVALID_ENUM_VALUE, "/kind"));
  }

  @Test
  @DisplayName("§7.1 AC-16: valueType is required for a measurement; a test has no value members")
  void kindForm() {
    assertDefinition(without(measurement(), "/valueType"), v(DEFINITION_FORM_MISMATCH, ""));
    assertDefinition(
        with(test(), "/valueType", "\"boolean\""), v(DEFINITION_FORM_MISMATCH, "/valueType"));
    assertDefinition(with(test(), "/unit", "\"" + M + "\""), v(DEFINITION_FORM_MISMATCH, "/unit"));
    assertDefinition(with(test(), "/range", "7"), v(DEFINITION_FORM_MISMATCH, "/range"));
    assertDefinition(
        with(measurement(), "/valueType", "\"float\""), v(INVALID_ENUM_VALUE, "/valueType"));
    for (String type : List.of("boolean", "string", "iri")) {
      JsonValue d = without(without(measurement(), "/unit"), "/range");
      assertDefinition(with(d, "/valueType", "\"" + type + "\""));
    }
  }

  @Test
  @DisplayName("§7.1 AC-17 EC-5: unit is required exactly for decimal and integer")
  void unitForm() {
    assertDefinition(without(measurement(), "/unit"), v(DEFINITION_FORM_MISMATCH, ""));
    assertDefinition(without(integerMeasurement(), "/unit"), v(DEFINITION_FORM_MISMATCH, ""));
    JsonValue bool = with(without(measurement(), "/range"), "/valueType", "\"boolean\"");
    assertDefinition(bool, v(DEFINITION_FORM_MISMATCH, "/unit"));
    assertDefinition(with(measurement(), "/unit", "\"km\""), v(INVALID_URI, "/unit"));
    assertDefinition(with(measurement(), "/unit", "5"), v(WRONG_JSON_TYPE, "/unit"));
  }

  @Test
  @DisplayName("§7.1 AC-18 EC-5 EC-6: range bounds are value strings of valueType, in order")
  void range() {
    String r = "/range";
    // EC-5: a typed value object is not a bound
    assertDefinition(
        with(
            measurement(),
            r + "/minimum",
            "{\"type\": \"decimal\", \"value\": \"1\", \"unit\": \"" + M + "\"}"),
        v(WRONG_JSON_TYPE, r + "/minimum"));
    assertDefinition(with(measurement(), r + "/minimum", "0"), v(WRONG_JSON_TYPE, r + "/minimum"));
    assertDefinition(
        with(measurement(), r + "/maximum", "true"), v(WRONG_JSON_TYPE, r + "/maximum"));
    assertDefinition(
        with(measurement(), r + "/minimum", "\"100000.50000001\""), v(INVALID_RANGE, r));
    // exact comparison: no binary floating point
    JsonValue exact = with(measurement(), r + "/minimum", "\"0.30000000000000001\"");
    assertDefinition(with(exact, r + "/maximum", "\"0.3\""), v(INVALID_RANGE, r));
    // EC-6: equal bounds (numerically) are valid
    assertDefinition(with(measurement(), r + "/minimum", "\"100000.50\""));
    assertDefinition(with(measurement(), r, "{}"));
    assertDefinition(without(measurement(), r + "/maximum"));
    assertDefinition(with(measurement(), r + "/step", "\"1\""), v(UNKNOWN_MEMBER, r + "/step"));
    for (String bad : List.of("1e3", "01", "-0", "1.", ".5", "+1", "", "km")) {
      assertDefinition(
          with(measurement(), r + "/minimum", "\"" + bad + "\""),
          v(INVALID_DECIMAL, r + "/minimum"));
    }
    assertDefinition(with(measurement(), r, "[]"), v(WRONG_JSON_TYPE, r));
    for (String type : List.of("boolean", "string", "iri")) {
      JsonValue d = without(measurement(), "/unit");
      assertDefinition(with(d, "/valueType", "\"" + type + "\""), v(DEFINITION_FORM_MISMATCH, r));
    }
    // integer: integer strings only (EC-5), then the order
    assertDefinition(with(integerMeasurement(), r, "{\"minimum\": \"-3\", \"maximum\": \"10\"}"));
    assertDefinition(
        with(integerMeasurement(), r, "{\"minimum\": \"1.0\"}"),
        v(INVALID_INTEGER_STRING, r + "/minimum"));
    assertDefinition(
        with(integerMeasurement(), r, "{\"minimum\": \"1\", \"maximum\": \"-0\"}"),
        v(INVALID_INTEGER_STRING, r + "/maximum"));
    assertDefinition(
        with(integerMeasurement(), r, "{\"minimum\": \"10\", \"maximum\": \"9\"}"),
        v(INVALID_RANGE, r));
    JsonValue integer = with(integerMeasurement(), r, "{\"minimum\": \"0\", \"maximum\": \"9\"}");
    assertThat(AssertionDefinition.read(integer).value().toJson()).isEqualTo(integer);
    // without a valid valueType, bounds are read as decimal strings and compared
    JsonValue noType = without(measurement(), "/valueType");
    assertDefinition(
        with(noType, r + "/maximum", "\"1.5x\""),
        v(DEFINITION_FORM_MISMATCH, ""),
        v(INVALID_DECIMAL, r + "/maximum"));
    assertDefinition(
        with(noType, r + "/maximum", "\"-1\""),
        v(DEFINITION_FORM_MISMATCH, ""),
        v(INVALID_RANGE, r));
  }

  @Test
  @DisplayName("§7.1 AC-18: a range read on its own has decimal string bounds in order")
  void rangeAlone() {
    assertViolations(ValueRange.of("1", "x"), v(INVALID_DECIMAL, "/maximum"));
    assertViolations(ValueRange.of("3", "1.5"), v(INVALID_RANGE, ""));
    assertViolations(
        ValueRange.read(json("{\"minimum\": {\"type\": \"decimal\", \"value\": \"1\"}}")),
        v(WRONG_JSON_TYPE, "/minimum"));
    assertThat(ValueRange.of(null, null).value().toJson().members()).isEmpty();
    ValueRange range = ValueRange.of("1", "2.5").value();
    assertThat(range.toJson()).isEqualTo(json("{\"minimum\": \"1\", \"maximum\": \"2.5\"}"));
    assertThat(range.minimum(ValueType.DECIMAL, KM))
        .isEqualTo(new TypedValue(ValueType.DECIMAL, "1", KM));
    assertThat(range.maximum(ValueType.DECIMAL, KM))
        .isEqualTo(new TypedValue(ValueType.DECIMAL, "2.5", KM));
    assertThat(ValueRange.of(null, null).value().minimum(ValueType.INTEGER, KM)).isNull();
    assertThat(ValueRange.of(null, null).value().maximum(ValueType.INTEGER, KM)).isNull();
    assertThatThrownBy(() -> range.maximum(ValueType.INTEGER, KM))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> new ValueRange("2", "1")).isInstanceOf(IllegalArgumentException.class);
  }

  @Test
  @DisplayName("§7.1 AC-19 EC-7: parameterSchema must be a valid JSON Schema 2020-12 document")
  void parameterSchema() {
    String s = "/parameterSchema";
    assertDefinition(with(test(), s, "{\"type\": \"strng\"}"), v(INVALID_SCHEMA, s));
    assertDefinition(
        with(test(), s, "{\"properties\": {\"a\": {\"minLength\": -1}}}"), v(INVALID_SCHEMA, s));
    assertDefinition(with(test(), s, "{\"required\": \"a\"}"), v(INVALID_SCHEMA, s));
    assertDefinition(with(test(), s, "{\"$ref\": \"https://example.org/s.json\"}"));
    assertDefinition(with(test(), s, "{\"anything\": {\"goes\": [1.5, null]}}"));
    assertDefinition(with(test(), s, "{\"minimum\": 0.5, \"multipleOf\": 1e-3}"));
    assertDefinition(with(test(), s, "\"x\""), v(WRONG_JSON_TYPE, s));
    assertDefinition(with(test(), s, "true"), v(WRONG_JSON_TYPE, s));
    assertDefinition(with(test(), s, "{\"minimum\": 1e99999999999}"), v(INVALID_SCHEMA, s));
    Validation<AssertionDefinition> bad =
        AssertionDefinition.read(with(test(), s, "{\"type\": \"strng\"}"));
    assertThat(bad.violations().get(0).message()).contains("json-schema.org/draft/2020-12");
  }

  @Test
  @DisplayName("§7.1 AC-19 AC-41: a schema nested deeper than the reader limit is RESOURCE_LIMIT")
  void deepSchema() {
    JsonValue schema = json("{}");
    for (int i = 0; i < 70; i++) {
      schema = new JsonObject(Map.of("not", schema));
    }
    assertDefinition(
        with(test(), "/parameterSchema", schema), v(RESOURCE_LIMIT, "/parameterSchema"));
  }

  @Test
  @DisplayName("§7.1 AC-19 AC-41: checking parameterSchema loads no remote resource")
  void noNetwork() {
    ProxySelector previous = ProxySelector.getDefault();
    List<URI> requested = new ArrayList<>();
    ProxySelector.setDefault(
        new ProxySelector() {
          @Override
          public List<Proxy> select(URI uri) {
            requested.add(uri);
            return List.of(Proxy.NO_PROXY);
          }

          @Override
          public void connectFailed(URI uri, SocketAddress sa, IOException e) {}
        });
    try {
      JsonValue d =
          with(
              test(),
              "/parameterSchema",
              "{\"$schema\": \"https://example.org/meta\", \"$id\": \"https://example.org/p\","
                  + " \"$ref\": \"https://example.org/s.json\","
                  + " \"properties\": {\"a\": {\"$ref\": \"http://example.org/a#/x\"},"
                  + " \"b\": {\"$dynamicRef\": \"https://example.org/b\"}}}");
      assertDefinition(d);
    } finally {
      ProxySelector.setDefault(previous);
    }
    assertThat(requested).isEmpty();
  }

  @Test
  @DisplayName("§7.1 AC-20: requiredDetails, dependencies and dimension")
  void optionalMembers() {
    assertDefinition(
        with(measurement(), "/requiredDetails/segments", "1"),
        v(WRONG_JSON_TYPE, "/requiredDetails/segments"));
    assertDefinition(
        with(measurement(), "/requiredDetails", "[]"), v(WRONG_JSON_TYPE, "/requiredDetails"));
    assertDefinition(with(measurement(), "/requiredDetails", "{}"));
    assertDefinition(with(measurement(), "/dependencies", "[]"));
    assertDefinition(
        with(measurement(), "/dependencies", "[1]"), v(WRONG_JSON_TYPE, "/dependencies/0"));
    assertDefinition(
        with(measurement(), "/dependencies/0/id", "\"s\""), v(INVALID_URI, "/dependencies/0/id"));
    assertDefinition(
        with(measurement(), "/dimension", "\"accuracy\""), v(INVALID_URI, "/dimension"));
  }
}
