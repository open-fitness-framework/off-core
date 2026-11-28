package org.openfitnessframework.off.core.json;

import static java.nio.charset.StandardCharsets.UTF_8;
import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.SourcePosition;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;

class OffJsonTest {

  static Validation<JsonValue> parse(String json) {
    return OffJson.parse(json.getBytes(UTF_8));
  }

  static Validation<JsonValue> parse(String json, JsonLimits limits) {
    return OffJson.parse(json.getBytes(UTF_8), limits);
  }

  static byte[] bytes(int... values) {
    byte[] result = new byte[values.length];
    for (int i = 0; i < values.length; i++) {
      result[i] = (byte) values[i];
    }
    return result;
  }

  /** {@code "} + raw bytes + {@code "}. */
  static byte[] quoted(int... values) {
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    out.write('"');
    out.writeBytes(bytes(values));
    out.write('"');
    return out.toByteArray();
  }

  static Violation single(Validation<?> result) {
    assertThat(result.isValid()).isFalse();
    assertThat(result.violations()).hasSize(1);
    return result.violations().get(0);
  }

  static void assertSingle(Validation<?> result, ViolationCode code) {
    assertThat(single(result).code()).isEqualTo(code);
  }

  @Nested
  @DisplayName("reading valid JSON")
  class Valid {

    @Test
    @DisplayName("§4.1 AC-4: numbers keep their exact text, strings their code points")
    void exactTree() {
      JsonValue value =
          parse(
                  "{\"n\": [5, 5.0, 5e0, -0, 1.50E+3, 12345678901234567890123],"
                      + " \"s\": \"a\\u00e9\\n\\\"\\\\\\/\\b\\f\\r\\t😀\","
                      + " \"t\": true, \"f\": false, \"z\": null, \"o\": {}, \"a\": []}")
              .value();
      JsonObject object = (JsonObject) value;
      assertThat(object.members().keySet()).containsExactly("n", "s", "t", "f", "z", "o", "a");
      assertThat(((JsonArray) object.get("n").orElseThrow()).elements())
          .containsExactly(
              new JsonNumber("5"),
              new JsonNumber("5.0"),
              new JsonNumber("5e0"),
              new JsonNumber("-0"),
              new JsonNumber("1.50E+3"),
              new JsonNumber("12345678901234567890123"));
      assertThat(object.get("s")).contains(new JsonString("aé\n\"\\/\b\f\r\t😀"));
      assertThat(object.get("t")).contains(JsonBoolean.TRUE);
      assertThat(object.get("f")).contains(JsonBoolean.FALSE);
      assertThat(object.get("z")).contains(JsonNull.INSTANCE);
      assertThat(object.get("o")).contains(new JsonObject(Map.of()));
      assertThat(object.get("a")).contains(new JsonArray(List.of()));
      assertThat(object.get("missing")).isEmpty();
    }

    @Test
    @DisplayName("§4.1 EC-2: top-level scalars are accepted")
    void topLevelScalars() {
      assertThat(parse("\"x\"").value()).isEqualTo(new JsonString("x"));
      assertThat(parse(" 42 ").value()).isEqualTo(new JsonNumber("42"));
      assertThat(parse("\r\n\ttrue\n").value()).isEqualTo(JsonBoolean.TRUE);
      assertThat(parse("null").value()).isEqualTo(JsonNull.INSTANCE);
    }

    @Test
    @DisplayName("§4.1 AC-9: noncharacters and private-use characters are kept unchanged")
    void noncharacters() {
      String text = "\uFFFE\uFDD0\uE000\uDB80\uDC00";
      assertThat(parse("\"" + text + "\"").value()).isEqualTo(new JsonString(text));
      assertThat(parse("\"\\uFFFE\\ufdd0\"").value()).isEqualTo(new JsonString("\uFFFE\uFDD0"));
    }

    @Test
    @DisplayName("§4.1 AC-9: composed and decomposed forms stay different (no normalization)")
    void noNormalization() {
      JsonValue composed = parse("\"\u00e9\"").value();
      JsonValue decomposed = parse("\"e\u0301\"").value();
      assertThat(composed).isNotEqualTo(decomposed);
      assertThat(parse("{\"\u00e9\": 1, \"e\u0301\": 2}").isValid()).isTrue();
    }

    @Test
    @DisplayName("§4.1 AC-8: a correctly escaped surrogate pair is accepted")
    void escapedPair() {
      assertThat(parse("\"\\uD83D\\uDE00\"").value()).isEqualTo(new JsonString("😀"));
      assertThat(parse("\"\\ud83d\\ude00\"").value()).isEqualTo(new JsonString("😀"));
    }

    @Test
    @DisplayName("§4.1: all valid UTF-8 lengths are decoded (2, 3 and 4 bytes, boundaries)")
    void utf8Boundaries() {
      String text = "\u0080\u07FF\u0800\uD7FF\uE000\uFFFF\uD800\uDC00\uDBFF\uDFFF";
      assertThat(parse("\"" + text + "\"").value()).isEqualTo(new JsonString(text));
    }

    @Test
    @DisplayName("§4.1 AC-13: the same bytes always give the same result")
    void deterministic() {
      String json = "{\"a\": [1, {\"b\": \"c\"}], \"a\": 2, \"x\": {\"y\": 1, \"y\": 2}}";
      assertThat(parse(json)).isEqualTo(parse(json));
      assertThat(parse("{\"a\": [1, 2.5]}")).isEqualTo(parse("{\"a\": [1, 2.5]}"));
    }
  }

  @Nested
  @DisplayName("duplicate members")
  class Duplicates {

    @Test
    @DisplayName("§4.1 AC-5: every duplicate at any depth is reported at its second occurrence")
    void allDuplicates() {
      Validation<JsonValue> result =
          parse("{\"a\": 1, \"b\": {\"c\": 1, \"c\": 2, \"c\": 3}, \"a\": [ {\"d\":1,\"d\":1} ]}");
      assertThat(result.violations())
          .extracting(Violation::code, Violation::pointer)
          .containsExactly(
              org.assertj.core.groups.Tuple.tuple(ViolationCode.DUPLICATE_MEMBER, "/b/c"),
              org.assertj.core.groups.Tuple.tuple(ViolationCode.DUPLICATE_MEMBER, "/b/c"),
              org.assertj.core.groups.Tuple.tuple(ViolationCode.DUPLICATE_MEMBER, "/a"),
              org.assertj.core.groups.Tuple.tuple(ViolationCode.DUPLICATE_MEMBER, "/a/0/d"));
      assertThat(result.violations().get(0).sourcePosition())
          .contains(new SourcePosition(23, 1, 24));
    }

    @Test
    @org.junit.jupiter.api.Timeout(10)
    @DisplayName("§4.1 AC-5: 100,000 duplicates on one line are reported in linear time")
    void manyDuplicates() {
      Validation<JsonValue> result = parse("{" + "\"a\":1,".repeat(99_999) + "\"a\":1}");
      assertThat(result.violations()).hasSize(99_999);
      assertThat(result.violations().get(99_998).sourcePosition())
          .contains(new SourcePosition(599_995, 1, 599_996));
    }

    @Test
    @DisplayName("§4.1 EC-3: names that differ only in escaping are duplicates")
    void escapedDuplicates() {
      Violation v = single(parse("{\"a\": 1, \"\\u0061\": 2}"));
      assertThat(v.code()).isEqualTo(ViolationCode.DUPLICATE_MEMBER);
      assertThat(v.pointer()).isEqualTo("/a");
    }

    @Test
    @DisplayName("§4.1: pointers escape ~ and / (RFC 6901)")
    void pointerEscaping() {
      Violation v = single(parse("{\"a/b~c\": 1, \"a/b~c\": 2}"));
      assertThat(v.pointer()).isEqualTo("/a~1b~0c");
    }

    @Test
    @DisplayName("§4.1 EC-4: a duplicate followed by a syntax error yields only the syntax error")
    void syntaxErrorWins() {
      assertSingle(parse("{\"a\": {\"b\": 1, \"b\": 2}, \"c\": tru}"), ViolationCode.JSON_SYNTAX);
    }
  }

  @Nested
  @DisplayName("syntax errors")
  class Syntax {

    @ParameterizedTest(name = "§4.1 AC-6: rejects {0}")
    @ValueSource(
        strings = {
          "{\"a\": 1 /* comment */}",
          "// comment\n{}",
          "{'a': 1}",
          "['a']",
          "{a: 1}",
          "{\"a\": 1,}",
          "[1, 2,]",
          "[,]",
          "{,}",
          "NaN",
          "[Infinity]",
          "-Infinity",
          "01",
          "[-01]",
          "+1",
          "\"a\tb\"",
          "\"a\u0000b\"",
          "\"a\u001fb\"",
          "{} x",
          "1 2",
          "{}}",
          "",
          "   \n\t ",
          "1.",
          ".5",
          "1.e5",
          "1e",
          "1e+",
          "-",
          "-a",
          "tru",
          "nul",
          "fals",
          "True",
          "{\"a\" 1}",
          "{\"a\": }",
          "[1 2]",
          "{\"a\": 1 \"b\": 2}",
          "\"unterminated",
          "\"bad escape \\x\"",
          "\"bad unicode \\u12G4\"",
          "\"short unicode \\u12\"",
          "\"\\uD800\\u12G4\"",
          "\"escape at end \\",
          "[1, 2",
          "{\"a\": 1",
          "{\"a\"",
          "{",
          "[",
          "[1,",
          "{\"a\":",
          "\u00e9",
          "[\u00a0]"
        })
    void rejectsNonJson(String json) {
      Validation<JsonValue> result = parse(json);
      Violation v = single(result);
      assertThat(v.code()).isEqualTo(ViolationCode.JSON_SYNTAX);
      assertThat(v.sourcePosition()).isPresent();
    }

    @Test
    @DisplayName("§4.1 AC-6: the position names byte offset, line and column")
    void position() {
      Violation v = single(parse("{\n  \"é\": [1,\n    2,]\n}"));
      assertThat(v.code()).isEqualTo(ViolationCode.JSON_SYNTAX);
      assertThat(v.sourcePosition()).contains(new SourcePosition(20, 3, 7));
      assertThat(v.pointer()).isEqualTo("/é/2");
      assertThat(v.message()).contains("line 3, column 7");
    }

    @Test
    @DisplayName("§4.1 AC-6: column counts characters, not bytes")
    void columnInCharacters() {
      Violation v = single(parse("[\"ééé\" x]"));
      assertThat(v.sourcePosition()).contains(new SourcePosition(10, 1, 8));
      assertThat(v.pointer()).isEqualTo("");
    }

    @Test
    @DisplayName("§4.1 EC-1: empty input is a syntax error at offset 0")
    void empty() {
      Violation v = single(OffJson.parse(new byte[0]));
      assertThat(v.code()).isEqualTo(ViolationCode.JSON_SYNTAX);
      assertThat(v.sourcePosition()).contains(new SourcePosition(0, 1, 1));
    }

    @Test
    @DisplayName("§4.1: the pointer names the value being read when reading stopped")
    void pointerOfSyntaxError() {
      assertThat(single(parse("{\"a\": {\"b\": [true, nul]}}")).pointer()).isEqualTo("/a/b/1");
      assertThat(single(parse("{\"a\": {\"b\" 1}}")).pointer()).isEqualTo("/a");
      assertThat(single(parse("[1, 2, x]")).pointer()).isEqualTo("/2");
    }

    @Test
    @DisplayName("§4.1: control characters and DEL outside strings are named in the message")
    void messages() {
      assertThat(single(parse("[\u0001]")).message()).contains("U+0001");
      assertThat(single(parse("[\u007f]")).message()).contains("U+007F");
      assertThat(single(parse("[\u00e9]")).message()).contains("U+00E9");
    }
  }

  @Nested
  @DisplayName("encoding errors")
  class Encoding {

    @Test
    @DisplayName("§4.1 AC-7: a UTF-8 byte order mark is rejected")
    void utf8Bom() {
      assertSingle(
          OffJson.parse(bytes(0xEF, 0xBB, 0xBF, '{', '}')), ViolationCode.INVALID_ENCODING);
    }

    @Test
    @DisplayName("§4.1 AC-7: UTF-16 and UTF-32 input is rejected (with and without BOM)")
    void utf16And32() {
      assertSingle(OffJson.parse(bytes(0xFE, 0xFF, 0, '1')), ViolationCode.INVALID_ENCODING);
      assertSingle(OffJson.parse(bytes(0xFF, 0xFE, '1', 0)), ViolationCode.INVALID_ENCODING);
      assertSingle(
          OffJson.parse("{}".getBytes(java.nio.charset.StandardCharsets.UTF_16BE)),
          ViolationCode.INVALID_ENCODING);
      assertSingle(
          OffJson.parse("{}".getBytes(java.nio.charset.StandardCharsets.UTF_16LE)),
          ViolationCode.INVALID_ENCODING);
      assertSingle(OffJson.parse(bytes(0, 0, 0, '1')), ViolationCode.INVALID_ENCODING);
      assertSingle(OffJson.parse(bytes('1', 0, 0, 0)), ViolationCode.INVALID_ENCODING);
      assertSingle(OffJson.parse(bytes(0, 0, 0xFE, 0xFF)), ViolationCode.INVALID_ENCODING);
    }

    @Test
    @DisplayName("§4.1 AC-7: invalid UTF-8 sequences are rejected")
    void invalidUtf8() {
      int[][] cases = {
        {0xC3}, // truncated 2-byte
        {0xE2, 0x82}, // truncated 3-byte
        {0xF0, 0x9F, 0x98}, // truncated 4-byte
        {0xC3, 0x41}, // invalid continuation
        {0xE2, 0x41, 0x82}, // invalid first continuation
        {0xE2, 0x82, 0x41}, // invalid second continuation
        {0xC0, 0xAF}, // overlong
        {0xC1, 0xBF}, // overlong
        {0xE0, 0x80, 0xAF}, // overlong 3-byte
        {0xF0, 0x80, 0x80, 0xAF}, // overlong 4-byte
        {0xED, 0xA0, 0x80}, // encoded high surrogate
        {0xED, 0xBF, 0xBF}, // encoded low surrogate
        {0xF4, 0x90, 0x80, 0x80}, // above U+10FFFF
        {0xF5, 0x80, 0x80, 0x80}, // above U+10FFFF
        {0xFF}, // invalid byte
        {0x80}, // lone continuation byte
        {0xBF}
      };
      for (int[] sequence : cases) {
        assertSingle(OffJson.parse(quoted(sequence)), ViolationCode.INVALID_ENCODING);
      }
    }

    @Test
    @DisplayName("§4.1 AC-7: invalid UTF-8 outside a string is an encoding error")
    void invalidUtf8OutsideString() {
      Violation v = single(OffJson.parse(bytes('[', 0xC3, ']')));
      assertThat(v.code()).isEqualTo(ViolationCode.INVALID_ENCODING);
      assertThat(v.sourcePosition()).contains(new SourcePosition(1, 1, 2));
      assertSingle(OffJson.parse(bytes('1', ' ', 0xFF)), ViolationCode.INVALID_ENCODING);
      assertSingle(OffJson.parse(bytes('"', 0xE2, 0x82)), ViolationCode.INVALID_ENCODING);
      assertSingle(OffJson.parse(bytes('"', 'a', 0xF0)), ViolationCode.INVALID_ENCODING);
    }

    @Test
    @DisplayName("§4.1 AC-7: the encoding error names the offending byte position")
    void encodingPosition() {
      Violation v =
          single(OffJson.parse(bytes('{', '"', 'a', '"', ':', '"', 0xED, 0xA0, 0x80, '"', '}')));
      assertThat(v.code()).isEqualTo(ViolationCode.INVALID_ENCODING);
      assertThat(v.pointer()).isEqualTo("/a");
      assertThat(v.sourcePosition()).contains(new SourcePosition(6, 1, 7));
      assertThat(v.message()).contains("surrogate");
    }

    @ParameterizedTest(name = "§4.1 AC-8: rejects escaped lone surrogate {0}")
    @ValueSource(
        strings = {
          "\"\\uD800\"",
          "\"\\uDC00\"",
          "\"\\uDBFF\\u0041\"",
          "\"\\uD800x\"",
          "\"\\uD800\\\\\"",
          "\"\\uD800\\n\"",
          "\"\\uD800\\uD800\"",
          "\"\\uDFFF\\uD800\"",
          "{\"\\uD800\": 1}"
        })
    void loneSurrogates(String json) {
      assertSingle(parse(json), ViolationCode.INVALID_ENCODING);
    }
  }

  @Nested
  @DisplayName("limits")
  class Limits {

    @Test
    @DisplayName("§4.1 AC-11: default limits")
    void defaults() {
      assertThat(JsonLimits.DEFAULTS)
          .isEqualTo(new JsonLimits(16_777_216, 64, 1_048_576, 1_000, 100_000, 100_000));
    }

    @Test
    @DisplayName("§4.1 AC-12: document size 16 MiB accepted, one byte more rejected")
    void documentSize() {
      byte[] atLimit = new byte[16 * 1024 * 1024];
      java.util.Arrays.fill(atLimit, (byte) ' ');
      atLimit[0] = '0';
      assertThat(OffJson.parse(atLimit).isValid()).isTrue();
      byte[] above = java.util.Arrays.copyOf(atLimit, atLimit.length + 1);
      above[above.length - 1] = ' ';
      Violation v = single(OffJson.parse(above));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.message()).contains("maxDocumentBytes");
      assertThat(v.pointer()).isEmpty();
    }

    @Test
    @DisplayName("§4.1 AC-12: nesting depth 64 accepted, 65 rejected")
    void depth() {
      assertThat(parse("[".repeat(64) + "]".repeat(64)).isValid()).isTrue();
      Violation v = single(parse("[".repeat(65) + "]".repeat(65)));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.message()).contains("maxDepth");
      assertThat(v.pointer()).isEqualTo("/0".repeat(64));
      assertThat(v.sourcePosition()).contains(new SourcePosition(64, 1, 65));
      assertSingle(
          parse("{\"a\":".repeat(65) + "1" + "}".repeat(65)), ViolationCode.RESOURCE_LIMIT);
    }

    @Test
    @DisplayName("§4.1 AC-12: string 1 MiB after unescaping accepted, one byte more rejected")
    void stringLength() {
      String atLimit = "a".repeat(1024 * 1024 - 2) + "é";
      assertThat(parse("\"" + atLimit + "\"").isValid()).isTrue();
      Violation v = single(parse("[\"" + atLimit + "a\"]"));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.message()).contains("maxStringBytes");
      assertThat(v.pointer()).isEqualTo("/0");
    }

    @Test
    @DisplayName("§4.1 AC-12: string length is counted after unescaping, member names included")
    void stringLengthCustom() {
      JsonLimits limits = JsonLimits.DEFAULTS.withMaxStringBytes(4);
      assertThat(parse("\"\\u0041\\u0042\\n\\t\"", limits).isValid()).isTrue();
      assertThat(parse("\"éé\"", limits).isValid()).isTrue();
      assertThat(parse("\"😀\"", limits).isValid()).isTrue();
      assertSingle(parse("\"ééa\"", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("\"😀a\"", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("\"\\u0800\\u0800\"", limits), ViolationCode.RESOURCE_LIMIT);
      Violation v = single(parse("{\"x\": {\"abcde\": 1}}", limits));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.pointer()).isEqualTo("/x");
    }

    @Test
    @DisplayName("§4.1 EC-7: number literal of 1,000 characters accepted, 1,001 rejected")
    void numberLength() {
      assertThat(parse("1" + "0".repeat(999)).isValid()).isTrue();
      assertThat(parse("-0." + "1".repeat(997)).isValid()).isTrue();
      Violation v = single(parse("{\"n\": " + "1" + "0".repeat(1000) + "}"));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.message()).contains("maxNumberLength");
      assertThat(v.pointer()).isEqualTo("/n");
      assertThat(v.sourcePosition()).contains(new SourcePosition(1006, 1, 1007));
      JsonLimits limits = JsonLimits.DEFAULTS.withMaxNumberLength(3);
      assertThat(parse("1e5", limits).isValid()).isTrue();
      assertSingle(parse("1e+5", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("-1.5", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("-1e5", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("-000", limits), ViolationCode.JSON_SYNTAX);
    }

    @Test
    @DisplayName("§4.1 AC-12: 100,000 array elements accepted, 100,001 rejected")
    void arrayElements() {
      assertThat(parse("[" + "0,".repeat(99_999) + "0]").isValid()).isTrue();
      Violation v = single(parse("[" + "0,".repeat(100_000) + "0]"));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.message()).contains("maxArrayElements");
      assertThat(v.pointer()).isEmpty();
    }

    @Test
    @DisplayName("§4.1 AC-12: 100,000 object members accepted, 100,001 rejected")
    void objectMembers() {
      StringBuilder sb = new StringBuilder("{");
      for (int i = 0; i < 100_000; i++) {
        sb.append(i == 0 ? "" : ",").append("\"m").append(i).append("\":0");
      }
      assertThat(parse(sb + "}").isValid()).isTrue();
      Violation v = single(parse(sb + ",\"x\":0}"));
      assertThat(v.code()).isEqualTo(ViolationCode.RESOURCE_LIMIT);
      assertThat(v.message()).contains("maxObjectMembers");
    }

    @Test
    @DisplayName("§4.1 AC-13: caller-defined limits apply")
    void customLimits() {
      JsonLimits limits =
          JsonLimits.DEFAULTS
              .withMaxDocumentBytes(20)
              .withMaxDepth(2)
              .withMaxObjectMembers(2)
              .withMaxArrayElements(2);
      assertThat(parse("{\"a\":[1,2],\"b\":{}}", limits).isValid()).isTrue();
      assertSingle(parse("{\"a\":[1,2],\"b\":{} }  ", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("[[[]]]", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("[1,2,3]", limits), ViolationCode.RESOURCE_LIMIT);
      assertSingle(parse("{\"a\":1,\"b\":2,\"c\":3}", limits), ViolationCode.RESOURCE_LIMIT);
      assertThat(parse("[[1]]", limits)).isEqualTo(parse("[[1]]", limits));
    }

    @Test
    @DisplayName("§4.1 AC-10: exactly one violation per limit, syntax or encoding error")
    void exactlyOne() {
      JsonLimits limits = JsonLimits.DEFAULTS.withMaxArrayElements(1);
      assertThat(parse("[1, 2, \"\\uD800\", x", limits).violations()).hasSize(1);
      assertThat(parse("[\"\\uD800\", x", limits).violations()).hasSize(1);
      assertThat(parse("{\"a\":1,\"a\":2,", limits).violations()).hasSize(1);
    }

    @Test
    @DisplayName("§4.1 AC-11: limits below 1 are a programming error")
    void invalidLimits() {
      org.assertj.core.api.Assertions.assertThatThrownBy(() -> JsonLimits.DEFAULTS.withMaxDepth(0))
          .isInstanceOf(IllegalArgumentException.class);
      for (java.util.function.IntFunction<JsonLimits> with :
          List.<java.util.function.IntFunction<JsonLimits>>of(
              JsonLimits.DEFAULTS::withMaxDocumentBytes,
              JsonLimits.DEFAULTS::withMaxStringBytes,
              JsonLimits.DEFAULTS::withMaxNumberLength,
              JsonLimits.DEFAULTS::withMaxObjectMembers,
              JsonLimits.DEFAULTS::withMaxArrayElements)) {
        org.assertj.core.api.Assertions.assertThatThrownBy(() -> with.apply(-1))
            .isInstanceOf(IllegalArgumentException.class);
        assertThat(with.apply(7)).isNotEqualTo(JsonLimits.DEFAULTS);
      }
    }
  }

  @Test
  @DisplayName("§4.1: a caller-defined depth of 50,000 does not overflow the stack")
  void deepNesting() {
    JsonLimits limits = JsonLimits.DEFAULTS.withMaxDepth(100_000);
    assertThat(parse("[".repeat(50_000) + "]".repeat(50_000), limits).isValid()).isTrue();
  }
}
