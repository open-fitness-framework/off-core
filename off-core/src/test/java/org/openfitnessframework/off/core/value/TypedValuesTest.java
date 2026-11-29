package org.openfitnessframework.off.core.value;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.assertj.core.groups.Tuple.tuple;

import java.math.BigDecimal;
import java.math.BigInteger;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.EnumSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;

class TypedValuesTest {

  private static final String KG = "https://qudt.org/vocab/unit/KiloGM";
  private static final String M = "https://qudt.org/vocab/unit/M";

  static Validation<TypedValue> parse(String json) {
    JsonValue node = OffJson.parse(json.getBytes(UTF_8)).value();
    return TypedValues.parse(node, "/tv");
  }

  static TypedValue decimal(String value) {
    return new TypedValue(ValueType.DECIMAL, value, KG);
  }

  static TypedValue integer(String value) {
    return new TypedValue(ValueType.INTEGER, value, KG);
  }

  static Validation<Boolean> compare(TypedValue a, String op, TypedValue b) {
    return TypedValues.compare(a, ComparisonOperator.fromSpecName(op).orElseThrow(), b);
  }

  @Nested
  @DisplayName("parsing")
  class Parsing {

    @Test
    @DisplayName("§4.2 AC-22: valid typed values of every type")
    void validTypes() {
      assertThat(parse("{\"type\": \"boolean\", \"value\": true}").value())
          .isEqualTo(new TypedValue(ValueType.BOOLEAN, "true", null));
      assertThat(parse("{\"value\": false, \"type\": \"boolean\"}").value().booleanValue())
          .isFalse();
      assertThat(
              parse("{\"type\": \"decimal\", \"value\": \"1.50\", \"unit\": \"" + KG + "\"}")
                  .value())
          .isEqualTo(decimal("1.50"));
      assertThat(
              parse("{\"type\": \"integer\", \"value\": \"-42\", \"unit\": \"" + M + "\"}")
                  .value()
                  .integerValue())
          .isEqualTo(BigInteger.valueOf(-42));
      assertThat(parse("{\"type\": \"string\", \"value\": \"é x\"}").value().value())
          .isEqualTo("é x");
      assertThat(parse("{\"type\": \"iri\", \"value\": \"urn:example:a#b\"}").value())
          .isEqualTo(new TypedValue(ValueType.IRI, "urn:example:a#b", null));
    }

    @Test
    @DisplayName("§4.2 AC-31: the original value string is preserved")
    void originalString() {
      TypedValue value =
          parse("{\"type\": \"decimal\", \"value\": \"1.50\", \"unit\": \"" + KG + "\"}").value();
      assertThat(value.value()).isEqualTo("1.50");
      assertThat(value.decimalValue()).isEqualByComparingTo(new BigDecimal("1.5"));
      assertThat(value.decimalValue().scale()).isEqualTo(2);
    }

    @Test
    @DisplayName("§4.2 AC-22: missing members, extra unit, unknown type and other members")
    void structure() {
      assertThat(parse("{}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(
              tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv"),
              tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv"));
      assertThat(parse("{\"type\": \"decimal\", \"value\": \"1\"}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv"));
      assertThat(parse("{\"type\": \"integer\", \"value\": \"1\"}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv"));
      assertThat(
              parse("{\"type\": \"string\", \"value\": \"1\", \"unit\": \"" + KG + "\"}")
                  .violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/unit"));
      assertThat(parse("{\"type\": \"Decimal\", \"value\": \"1\"}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/type"));
      assertThat(parse("{\"type\": 1, \"value\": \"1\"}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/type"));
      assertThat(parse("{\"type\": \"string\", \"value\": \"x\", \"note\": 1}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/note"));
      assertThat(TypedValues.parse(new JsonNumber("1"), "/tv").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv"));
    }

    @Test
    @DisplayName("§4.2 AC-2: all violations are collected in member order")
    void collected() {
      assertThat(
              parse(
                      "{\"x\": 1, \"type\": \"decimal\", \"value\": \"01\", \"unit\": \"kg\","
                          + " \"y\": 2}")
                  .violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(
              tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/x"),
              tuple(ViolationCode.INVALID_DECIMAL, "/tv/value"),
              tuple(ViolationCode.INVALID_URI, "/tv/unit"),
              tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/y"));
      assertThat(parse("{\"type\": \"unknown\", \"unit\": 5, \"value\": 1}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(
              tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/type"),
              tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/unit"));
    }

    @ParameterizedTest(name = "§4.2 AC-23: {0} has the wrong JSON type for value")
    @ValueSource(
        strings = {
          "{\"type\": \"decimal\", \"value\": 1.5, \"unit\": \"" + KG + "\"}",
          "{\"type\": \"integer\", \"value\": 1, \"unit\": \"" + KG + "\"}",
          "{\"type\": \"boolean\", \"value\": \"true\"}",
          "{\"type\": \"boolean\", \"value\": null}",
          "{\"type\": \"string\", \"value\": 1}",
          "{\"type\": \"string\", \"value\": null}",
          "{\"type\": \"iri\", \"value\": [\"urn:x\"]}"
        })
    void wrongJsonType(String json) {
      assertThat(parse(json).violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/value"));
    }

    @ParameterizedTest(name = "§4.2 AC-24: decimal {0} is valid")
    @ValueSource(strings = {"0", "0.0", "-0.5", "1.50", "123456789012345678901234567890.1"})
    void validDecimals(String value) {
      assertThat(
              parse(
                      "{\"type\": \"decimal\", \"value\": \""
                          + value
                          + "\", \"unit\": \""
                          + KG
                          + "\"}")
                  .isValid())
          .isTrue();
    }

    @ParameterizedTest(name = "§4.2 AC-24: decimal \"{0}\" is rejected with INVALID_DECIMAL")
    @ValueSource(
        strings = {
          "-0",
          "-0.0",
          "-0.000",
          ".5",
          "5.",
          "05",
          "+1",
          "1e3",
          "1E3",
          " 1",
          "1 ",
          "NaN",
          "Infinity",
          "",
          "-",
          "1.2.3",
          "0x10",
          "١"
        })
    void invalidDecimals(String value) {
      assertThat(
              parse(
                      "{\"type\": \"decimal\", \"value\": \""
                          + value
                          + "\", \"unit\": \""
                          + KG
                          + "\"}")
                  .violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_DECIMAL, "/tv/value"));
    }

    @Test
    @DisplayName("§4.2 AC-25: integer strings have no size limit")
    void bigIntegers() {
      String big = "9".repeat(500);
      assertThat(
              parse("{\"type\": \"integer\", \"value\": \"" + big + "\", \"unit\": \"" + KG + "\"}")
                  .value()
                  .integerValue())
          .isEqualTo(new BigInteger(big));
    }

    @ParameterizedTest(name = "§4.2 AC-25: integer \"{0}\" is rejected with INVALID_INTEGER_STRING")
    @ValueSource(strings = {"-0", "01", "+1", "1.0", "1e3", "", " 1", "-", "1_000"})
    void invalidIntegers(String value) {
      assertThat(
              parse(
                      "{\"type\": \"integer\", \"value\": \""
                          + value
                          + "\", \"unit\": \""
                          + KG
                          + "\"}")
                  .violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_INTEGER_STRING, "/tv/value"));
    }

    @Test
    @DisplayName("§4.2 AC-26: iri values must be absolute URIs")
    void iri() {
      assertThat(parse("{\"type\": \"iri\", \"value\": \"/relative\"}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_URI, "/tv/value"));
      assertThat(parse("{\"type\": \"iri\", \"value\": \"https://ex.example/ä\"}").violations())
          .extracting(Violation::code)
          .containsExactly(ViolationCode.INVALID_URI);
    }

    @Test
    @DisplayName("§4.2 AC-22: unit must be an absolute URI string")
    void unit() {
      assertThat(parse("{\"type\": \"decimal\", \"value\": \"1\", \"unit\": 1}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_TYPED_VALUE, "/tv/unit"));
      assertThat(parse("{\"type\": \"decimal\", \"value\": \"1\", \"unit\": \"kg\"}").violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(tuple(ViolationCode.INVALID_URI, "/tv/unit"));
    }

    @Test
    @DisplayName("§4.2: the TypedValue constructor rejects invalid values")
    void constructor() {
      assertThatThrownBy(() -> new TypedValue(ValueType.DECIMAL, "1", null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new TypedValue(ValueType.STRING, "1", KG))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new TypedValue(ValueType.DECIMAL, "1", "kg"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new TypedValue(ValueType.DECIMAL, "-0", KG))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new TypedValue(ValueType.BOOLEAN, "yes", null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> new TypedValue(ValueType.IRI, "x", null))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> decimal("1").integerValue())
          .isInstanceOf(IllegalStateException.class);
      assertThatThrownBy(() -> integer("1").decimalValue())
          .isInstanceOf(IllegalStateException.class);
      assertThatThrownBy(() -> integer("1").booleanValue())
          .isInstanceOf(IllegalStateException.class);
      assertThat(new TypedValue(ValueType.BOOLEAN, "true", null).booleanValue()).isTrue();
    }

    @Test
    @DisplayName("§4.2: type and operator names")
    void names() {
      for (ValueType type : ValueType.values()) {
        assertThat(ValueType.fromSpecName(type.specName())).contains(type);
      }
      assertThat(ValueType.fromSpecName("DECIMAL")).isEmpty();
      for (ComparisonOperator op : ComparisonOperator.values()) {
        assertThat(ComparisonOperator.fromSpecName(op.specName())).contains(op);
      }
      assertThat(ComparisonOperator.fromSpecName("EQ")).isEmpty();
      assertThat(ComparisonOperator.fromSpecName("contains")).isEmpty();
    }
  }

  @Nested
  @DisplayName("comparing")
  class Comparing {

    @ParameterizedTest(name = "§4.2 AC-27: decimal {0} {1} {2} is {3}")
    @CsvSource({
      "1.50, eq, 1.5, true",
      "1.50, ne, 1.5, false",
      "0.1, lt, 0.10000000000000000001, true",
      "0.10000000000000000001, gt, 0.1, true",
      "0.0, eq, 0, true",
      "-0.5, lt, 0, true",
      "2, lte, 2.00, true",
      "2, gte, 2.01, false",
      "2.01, gte, 2, true",
      "1, lte, 0.999999999999999999999, false"
    })
    void decimals(String a, String op, String b, boolean expected) {
      assertThat(compare(decimal(a), op, decimal(b)).value()).isEqualTo(expected);
    }

    @ParameterizedTest(name = "§4.2 AC-28: integer {0} {1} {2} is {3}")
    @CsvSource({
      "9007199254740993, gt, 9007199254740992, true",
      "-5, lt, 3, true",
      "7, eq, 7, true",
      "7, ne, 7, false",
      "7, lte, 6, false",
      "7, gte, 7, true"
    })
    void integers(String a, String op, String b, boolean expected) {
      assertThat(compare(integer(a), op, integer(b)).value()).isEqualTo(expected);
    }

    @Test
    @DisplayName("§4.2 AC-28: eq and ne for boolean, string and iri compare exactly")
    void equality() {
      TypedValue t = new TypedValue(ValueType.BOOLEAN, "true", null);
      TypedValue f = new TypedValue(ValueType.BOOLEAN, "false", null);
      assertThat(compare(t, "eq", t).value()).isTrue();
      assertThat(compare(t, "ne", f).value()).isTrue();
      TypedValue composed = new TypedValue(ValueType.STRING, "é", null);
      TypedValue decomposed = new TypedValue(ValueType.STRING, "é", null);
      assertThat(compare(composed, "eq", decomposed).value()).isFalse();
      assertThat(compare(composed, "eq", composed).value()).isTrue();
      TypedValue a = new TypedValue(ValueType.IRI, "https://example.org/a", null);
      TypedValue b = new TypedValue(ValueType.IRI, "https://example.org/a/", null);
      assertThat(compare(a, "ne", b).value()).isTrue();
      assertThat(compare(a, "eq", b).value()).isFalse();
    }

    @ParameterizedTest(name = "§4.2 AC-28: {0} with lt/lte/gt/gte yields OPERATOR_NOT_ALLOWED")
    @EnumSource(
        value = ValueType.class,
        names = {"BOOLEAN", "STRING", "IRI"})
    void operatorNotAllowed(ValueType type) {
      TypedValue value =
          new TypedValue(type, type == ValueType.BOOLEAN ? "true" : "urn:example:x", null);
      for (String op : new String[] {"lt", "lte", "gt", "gte"}) {
        assertThat(compare(value, op, value).violations())
            .extracting(Violation::code)
            .containsExactly(ViolationCode.OPERATOR_NOT_ALLOWED);
      }
    }

    @Test
    @DisplayName("§4.2 AC-29: different types yield TYPE_MISMATCH for every operator, also ne")
    void typeMismatch() {
      for (ComparisonOperator op : ComparisonOperator.values()) {
        Validation<Boolean> result = TypedValues.compare(integer("1"), op, decimal("1"), "/r");
        assertThat(result.violations())
            .extracting(Violation::code, Violation::pointer)
            .containsExactly(tuple(ViolationCode.TYPE_MISMATCH, "/r"));
      }
      TypedValue string = new TypedValue(ValueType.STRING, "1", null);
      assertThat(compare(string, "ne", integer("1")).violations())
          .extracting(Violation::code)
          .containsExactly(ViolationCode.TYPE_MISMATCH);
      assertThat(compare(string, "lt", integer("1")).violations())
          .extracting(Violation::code)
          .containsExactly(ViolationCode.OPERATOR_NOT_ALLOWED, ViolationCode.TYPE_MISMATCH);
      assertThat(compare(integer("1"), "gt", string).violations())
          .extracting(Violation::code)
          .containsExactly(ViolationCode.OPERATOR_NOT_ALLOWED, ViolationCode.TYPE_MISMATCH);
    }

    @Test
    @DisplayName("§4.2 AC-30: different units yield UNIT_MISMATCH for every operator, also ne")
    void unitMismatch() {
      for (ComparisonOperator op : ComparisonOperator.values()) {
        assertThat(
                TypedValues.compare(decimal("1"), op, new TypedValue(ValueType.DECIMAL, "1", M), "")
                    .violations())
            .extracting(Violation::code)
            .containsExactly(ViolationCode.UNIT_MISMATCH);
      }
      TypedValue upper =
          new TypedValue(ValueType.INTEGER, "1", KG.toUpperCase(java.util.Locale.ROOT));
      assertThat(compare(integer("1"), "ne", upper).violations())
          .extracting(Violation::code)
          .containsExactly(ViolationCode.UNIT_MISMATCH);
    }

    @Test
    @DisplayName("§4.2 EC-9: boolean true eq true is true, lt is OPERATOR_NOT_ALLOWED")
    void booleanEdgeCase() {
      TypedValue t = new TypedValue(ValueType.BOOLEAN, "true", null);
      assertThat(compare(t, "eq", t).value()).isTrue();
      assertThat(compare(t, "lt", t).violations())
          .extracting(Violation::code)
          .containsExactly(ViolationCode.OPERATOR_NOT_ALLOWED);
    }
  }

  @Nested
  @DisplayName("Value strings without a typed value object (range bounds, PROJ-15 AC-18)")
  class ValueStrings {

    @Test
    @DisplayName("isValidValue checks the grammar of each value type")
    void isValidValue() {
      assertThat(TypedValues.isValidValue(ValueType.DECIMAL, "0.30")).isTrue();
      assertThat(TypedValues.isValidValue(ValueType.DECIMAL, "-0")).isFalse();
      assertThat(TypedValues.isValidValue(ValueType.DECIMAL, "1e3")).isFalse();
      assertThat(TypedValues.isValidValue(ValueType.INTEGER, "-12")).isTrue();
      assertThat(TypedValues.isValidValue(ValueType.INTEGER, "1.0")).isFalse();
      assertThat(TypedValues.isValidValue(ValueType.BOOLEAN, "true")).isTrue();
      assertThat(TypedValues.isValidValue(ValueType.IRI, "km")).isFalse();
      assertThat(TypedValues.isValidValue(ValueType.STRING, "")).isTrue();
    }

    @ParameterizedTest(name = "{0} vs {1} -> {2}")
    @CsvSource({"0.3, 0.30000000000000001, -1", "1.50, 1.5, 0", "10, 9.99, 1", "-2, 1, -1"})
    @DisplayName("compareNumericValues compares exactly, integer and decimal strings mixed")
    void compareNumericValues(String left, String right, int expected) {
      assertThat(Integer.signum(TypedValues.compareNumericValues(left, right))).isEqualTo(expected);
    }

    @Test
    @DisplayName("compareNumericValues rejects strings that are not decimal strings")
    void compareRejectsInvalid() {
      assertThatThrownBy(() -> TypedValues.compareNumericValues("1", "x"))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> TypedValues.compareNumericValues("01", "1"))
          .isInstanceOf(IllegalArgumentException.class);
    }
  }
}
