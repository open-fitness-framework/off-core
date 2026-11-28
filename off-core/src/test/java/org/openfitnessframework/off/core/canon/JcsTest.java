package org.openfitnessframework.off.core.canon;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Random;
import java.util.TimeZone;
import java.util.function.Function;
import org.erdtman.jcs.JsonCanonicalizer;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonNull;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.TrustPolicy;

class JcsTest {

  static JsonValue parse(String json) {
    return OffJson.parse(json.getBytes(StandardCharsets.UTF_8)).value();
  }

  static String jcs(String json) {
    return new String(Jcs.write(parse(json)).value(), StandardCharsets.UTF_8);
  }

  static byte[] resource(String name) {
    try (InputStream in = Objects.requireNonNull(JcsTest.class.getResourceAsStream(name))) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  // ---------------------------------------------------------------- AC-1, EC-1, EC-2

  @Test
  @DisplayName("§4.1 AC-1: JCS bytes are UTF-8, no whitespace, no newline, members sorted")
  void basicForm() {
    byte[] bytes = Jcs.write(parse("{ \"b\" : [ 1 , true , null ] ,\n \"a\" : \"x\" }\n")).value();
    assertThat(new String(bytes, StandardCharsets.UTF_8))
        .isEqualTo("{\"a\":\"x\",\"b\":[1,true,null]}");
    assertThat(bytes[0]).isEqualTo((byte) '{');
    assertThat(bytes[bytes.length - 1]).isEqualTo((byte) '}');
  }

  @Test
  @DisplayName("§4.1 EC-1: empty object and empty array")
  void empty() {
    assertThat(Jcs.write(new JsonObject(Map.of())).value()).containsExactly('{', '}');
    assertThat(Jcs.write(new JsonArray(List.of())).value()).containsExactly('[', ']');
    assertThat(jcs("\"\"")).isEqualTo("\"\"");
    assertThat(jcs("false")).isEqualTo("false");
  }

  @Test
  @DisplayName("§4.1 EC-2: minimal RFC 8785 string escapes")
  void escapes() {
    assertThat(Jcs.write(new JsonString("€")).value()).containsExactly('"', 0xe2, 0x82, 0xac, '"');
    assertThat(jcs("\"\\u001f\"")).isEqualTo("\"\\u001f\"");
    assertThat(jcs("\"\\\"\"")).isEqualTo("\"\\\"\"");
    assertThat(jcs("\"\\\\\"")).isEqualTo("\"\\\\\"");
    assertThat(jcs("\"\\/\"")).isEqualTo("\"/\"");
    assertThat(jcs("\"\\b\\f\\n\\r\\t\\u0000\\u007f\\u2028\""))
        .isEqualTo("\"\\b\\f\\n\\r\\t\\u0000\u007f\u2028\"");
  }

  // ---------------------------------------------------------------- AC-2

  @ParameterizedTest(name = "§4.1 AC-2: {0} is NOT_CANONICALIZABLE")
  @ValueSource(
      strings = {
        "0.1",
        "1.0",
        "1e3",
        "1E3",
        "-0",
        "9007199254740992",
        "-9007199254740992",
        "12345678901234567890"
      })
  void notCanonicalizable(String number) {
    Validation<byte[]> result = Jcs.write(parse("{\"a\":[1," + number + "]}"));
    assertThat(result.isValid()).isFalse();
    assertThat(result.violations())
        .extracting(Violation::code, Violation::pointer)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(ViolationCode.NOT_CANONICALIZABLE, "/a/1"));
  }

  @Test
  @DisplayName("§4.1 AC-2: every non-integer number is reported, in document order")
  void allNumbersReported() {
    Validation<byte[]> result = Jcs.write(parse("{\"x\":0.5,\"y\":{\"a/b\":[2,1e1]},\"z\":3}"));
    assertThat(result.violations())
        .extracting(Violation::pointer)
        .containsExactly("/x", "/y/a~1b/1");
    assertThat(result.violations())
        .extracting(Violation::code)
        .containsOnly(ViolationCode.NOT_CANONICALIZABLE);
  }

  @ParameterizedTest(name = "§4.1 AC-2: {0} is canonicalizable")
  @ValueSource(strings = {"0", "-1", "9007199254740991", "-9007199254740991", "42"})
  void safeIntegers(String number) {
    assertThat(jcs(number)).isEqualTo(number);
  }

  // ---------------------------------------------------------------- AC-3

  static List<Object[]> models() {
    List<Object[]> out = new ArrayList<>();
    out.add(model("/spec/a1-profile.json", FitnessProfile::read));
    out.add(model("/spec/a2-report-credential.json", FitnessReportCredential::read));
    out.add(model("/spec/a3-trust-policy-on-curve-key.json", TrustPolicy::read));
    out.add(model("/spec/a4-request.json", EvaluationRequest::read));
    out.add(model("/spec/a5-decision.json", FitnessDecision::read));
    return out;
  }

  private static <T extends JsonConvertible> Object[] model(
      String name, Function<byte[], Validation<T>> read) {
    return new Object[] {name, read};
  }

  @Test
  @DisplayName("§4.1 AC-3: model objects are written as the JCS of their tree and read back equal")
  @SuppressWarnings("unchecked")
  void modelObjects() {
    for (Object[] m : models()) {
      Function<byte[], Validation<JsonConvertible>> read =
          (Function<byte[], Validation<JsonConvertible>>) m[1];
      JsonConvertible model = read.apply(resource((String) m[0])).value();
      byte[] bytes = Jcs.write(model).value();
      assertThat(bytes).as((String) m[0]).isEqualTo(Jcs.write(model.toJson()).value());
      assertThat(read.apply(bytes).value()).as((String) m[0]).isEqualTo(model);
      assertThat(Jcs.write(model).value()).isEqualTo(bytes);
    }
  }

  @Test
  @DisplayName("§4.1 AC-3: JCS of a model equals the JCS of the original document")
  void modelMatchesDocument() {
    byte[] original = resource("/spec/a1-profile.json");
    FitnessProfile profile = FitnessProfile.read(original).value();
    assertThat(Jcs.write(profile).value())
        .isEqualTo(Jcs.write(OffJson.parse(original).value()).value());
  }

  // ---------------------------------------------------------------- AC-4

  @Test
  @DisplayName("§4.1 AC-4: member order does not change the bytes")
  void memberOrder() {
    Map<String, JsonValue> ab = new LinkedHashMap<>();
    ab.put("a", new JsonNumber("1"));
    ab.put("b", new JsonArray(List.of(new JsonNumber("1"), new JsonNumber("2"))));
    Map<String, JsonValue> ba = new LinkedHashMap<>();
    ba.put("b", ab.get("b"));
    ba.put("a", ab.get("a"));
    assertThat(Jcs.write(new JsonObject(ab)).value())
        .isEqualTo(Jcs.write(new JsonObject(ba)).value());
  }

  @Test
  @DisplayName("§4.1 AC-4: same bytes with any default locale and time zone, writing twice")
  void localeAndTimeZone() {
    JsonValue tree = OffJson.parse(resource("/spec/a2-report-credential.json")).value();
    byte[] reference = Jcs.write(tree).value();
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    try {
      for (String tag : List.of("tr-TR", "ar-EG", "hi-IN", "de-DE", "th-TH-u-nu-thai")) {
        Locale.setDefault(Locale.forLanguageTag(tag));
        TimeZone.setDefault(TimeZone.getTimeZone("Pacific/Kiritimati"));
        assertThat(Jcs.write(tree).value()).as(tag).isEqualTo(reference);
      }
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
    assertThat(Jcs.write(tree).value()).isEqualTo(reference);
  }

  // ---------------------------------------------------------------- AC-5

  @Test
  @DisplayName("§4.1 AC-5: RFC 8785 §3.2.3 sorting vector (UTF-16 code units)")
  void rfcSorting() {
    String input =
        "{"
            + "  \"\\u20ac\": \"Euro Sign\","
            + "  \"\\r\": \"Carriage Return\","
            + "  \"\\ufb33\": \"Hebrew Letter Dalet With Dagesh\","
            + "  \"1\": \"One\","
            + "  \"\\ud83d\\ude00\": \"Emoji: Grinning Face\","
            + "  \"\\u0080\": \"Control\","
            + "  \"\\u00f6\": \"Latin Small Letter O With Diaeresis\""
            + "}";
    String expected =
        "{\"\\r\":\"Carriage Return\",\"1\":\"One\",\"\u0080\":\"Control\","
            + "\"\u00f6\":\"Latin Small Letter O With Diaeresis\",\"\u20ac\":\"Euro Sign\","
            + "\"\ud83d\ude00\":\"Emoji: Grinning Face\","
            + "\"\ufb33\":\"Hebrew Letter Dalet With Dagesh\"}";
    assertThat(Jcs.write(parse(input)).value())
        .isEqualTo(expected.getBytes(StandardCharsets.UTF_8));
  }

  @Test
  @DisplayName("§4.1 AC-5: RFC 8785 §3.2.2 vector with integer numbers only")
  void rfcStringsAndLiterals() {
    String input =
        "{   \"numbers\": [333333333, 4, 2, 9007199254740991, -1, 0],"
            + "  \"string\": \"\\u20ac$\\u000F\\u000aA'\\u0042\\u0022\\u005c\\\\\\\"\\/\","
            + "  \"literals\": [null, true, false] }";
    String expected =
        "{\"literals\":[null,true,false],\"numbers\":[333333333,4,2,9007199254740991,-1,0],"
            + "\"string\":\"\u20ac$\\u000f\\nA'B\\\"\\\\\\\\\\\"/\"}";
    assertThat(new String(Jcs.write(parse(input)).value(), StandardCharsets.UTF_8))
        .isEqualTo(expected);
  }

  @Test
  @DisplayName("§4.1 AC-5: \\u20ac sorts before \\ud83d\\ude00 (UTF-16, not code points)")
  void utf16NotCodePoints() {
    // U+1F600 is above U+FB33 as a code point, but its high surrogate D83D is below FB33
    assertThat(jcs("{\"\\ufb33\":1,\"\\ud83d\\ude00\":2,\"\\u20ac\":3}"))
        .isEqualTo("{\"\u20ac\":3,\"\ud83d\ude00\":2,\"\ufb33\":1}");
  }

  @Test
  @DisplayName("§4.1 AC-5: same output as an independent RFC 8785 implementation")
  void crossCheck() throws IOException {
    Random random = new Random(8785);
    for (int i = 0; i < 500; i++) {
      // the oracle accepts only an object or array at the top
      JsonValue tree = new JsonArray(List.of(randomTree(random, 0)));
      byte[] ours = Jcs.write(tree).value();
      byte[] theirs = new JsonCanonicalizer(ours).getEncodedUTF8();
      assertThat(ours).isEqualTo(theirs);
      // our output fed back is unchanged by the oracle, and the oracle's input order is irrelevant
      byte[] pretty = pretty(tree).getBytes(StandardCharsets.UTF_8);
      assertThat(new JsonCanonicalizer(pretty).getEncodedUTF8()).isEqualTo(ours);
    }
  }

  private static JsonValue randomTree(Random r, int depth) {
    int kind = depth > 3 ? r.nextInt(4) : r.nextInt(6);
    return switch (kind) {
      case 0 -> new JsonNull();
      case 1 -> new JsonBoolean(r.nextBoolean());
      case 2 -> new JsonNumber(Long.toString(r.nextLong() % 9007199254740991L));
      case 3 -> new JsonString(randomString(r));
      case 4 -> {
        List<JsonValue> elements = new ArrayList<>();
        int n = r.nextInt(4);
        for (int i = 0; i < n; i++) {
          elements.add(randomTree(r, depth + 1));
        }
        yield new JsonArray(elements);
      }
      default -> {
        Map<String, JsonValue> members = new LinkedHashMap<>();
        int n = r.nextInt(5);
        for (int i = 0; i < n; i++) {
          members.put(randomString(r), randomTree(r, depth + 1));
        }
        yield new JsonObject(members);
      }
    };
  }

  private static String randomString(Random r) {
    int[] pool = {0x0, 0x1f, 0x7f, 'a', 'Z', '"', '\\', '/', 0xe9, 0x20ac, 0xfb33, 0x1f600, 0x2028};
    StringBuilder sb = new StringBuilder();
    int n = r.nextInt(5);
    for (int i = 0; i < n; i++) {
      sb.appendCodePoint(pool[r.nextInt(pool.length)]);
    }
    return sb.toString();
  }

  /** Non-canonical text: reversed member order, whitespace, \\u escapes for everything. */
  private static String pretty(JsonValue v) {
    return switch (v) {
      case JsonNull z -> " null ";
      case JsonBoolean b -> b.value() ? "true" : "false";
      case JsonNumber n -> n.text();
      case JsonString s -> escapeAll(s.value());
      case JsonArray a -> {
        List<String> parts = new ArrayList<>();
        a.elements().forEach(e -> parts.add(pretty(e)));
        yield "[ " + String.join(" ,\n ", parts) + " ]";
      }
      case JsonObject o -> {
        List<String> parts = new ArrayList<>();
        o.members().forEach((k, e) -> parts.add(0, escapeAll(k) + " : " + pretty(e)));
        yield "{\n  " + String.join(",\n  ", parts) + "\n}";
      }
    };
  }

  private static String escapeAll(String s) {
    StringBuilder sb = new StringBuilder("\"");
    for (int i = 0; i < s.length(); i++) {
      sb.append(String.format(Locale.ROOT, "\\u%04x", (int) s.charAt(i)));
    }
    return sb.append('"').toString();
  }

  // ---------------------------------------------------------------- AC-6, EC-3

  @Test
  @DisplayName("§4.1 AC-6 / EC-3: parameter equality is JCS byte equality")
  void parametersEqual() {
    JsonObject a = (JsonObject) parse("{\"a\": 1, \"b\": [1, 2]}");
    JsonObject b = (JsonObject) parse("{\"b\": [1, 2], \"a\": 1}");
    JsonObject c = (JsonObject) parse("{\"b\": [2, 1], \"a\": 1}");
    assertThat(Jcs.parametersEqual(a, b)).isTrue();
    assertThat(Jcs.parametersEqual(a, c)).isFalse();
    assertThat(Jcs.parametersEqual((JsonObject) parse("{}"), (JsonObject) parse("{\"a\":null}")))
        .isFalse();
    assertThat(
            Jcs.parametersEqual(
                (JsonObject) parse("{\"s\":\"\\u00e9\"}"), (JsonObject) parse("{\"s\":\"é\"}")))
        .isTrue();
    assertThat(
            Jcs.parametersEqual(
                (JsonObject) parse("{\"s\":\"e\\u0301\"}"), (JsonObject) parse("{\"s\":\"é\"}")))
        .isFalse();
    assertThat(Jcs.parametersEqual((JsonObject) parse("{}"), (JsonObject) parse("{}"))).isTrue();
  }

  @Test
  @DisplayName("§4.1 AC-6: parameters with a non-integer number are a programming error")
  void parametersNotCanonicalizable() {
    JsonObject bad = (JsonObject) parse("{\"a\": 1.5}");
    JsonObject good = (JsonObject) parse("{}");
    assertThatThrownBy(() -> Jcs.parametersEqual(bad, good))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> Jcs.parametersEqual(good, bad))
        .isInstanceOf(IllegalArgumentException.class);
  }

  // ---------------------------------------------------------------- AC-10

  @Test
  @DisplayName("§4.3 AC-10: producer helper returns JCS bytes and an ArtifactRef that verifies")
  void pinTree() {
    JsonValue tree = parse("{ \"b\": 1, \"a\": \"x\" }");
    PinnedArtifact pinned = Jcs.pin("https://example.org/a", tree).value();
    assertThat(pinned.bytes()).isEqualTo(Jcs.write(tree).value());
    assertThat(pinned.ref().id()).isEqualTo("https://example.org/a");
    assertThat(pinned.ref().digest()).isEqualTo(Digests.sha256(pinned.bytes()));
    assertThat(Digests.verify(pinned.ref(), pinned.bytes()).isValid()).isTrue();
    // bytes are copied out
    pinned.bytes()[0] = 'X';
    assertThat(pinned.bytes()[0]).isEqualTo((byte) '{');
    assertThat(pinned).isEqualTo(Jcs.pin("https://example.org/a", tree).value());
    assertThat(pinned.hashCode())
        .isEqualTo(Jcs.pin("https://example.org/a", tree).value().hashCode());
    assertThat(pinned).isNotEqualTo(Jcs.pin("https://example.org/b", tree).value());
    assertThat(pinned).isNotEqualTo("x");
    assertThat(pinned.toString()).contains("length=");
  }

  @Test
  @DisplayName("§4.3 AC-10: producer helper for a model object")
  void pinModel() {
    FitnessProfile profile = FitnessProfile.read(resource("/spec/a1-profile.json")).value();
    PinnedArtifact pinned = Jcs.pin(profile.id(), profile).value();
    assertThat(FitnessProfile.read(pinned.bytes()).value()).isEqualTo(profile);
    ArtifactRef ref = pinned.ref();
    assertThat(Digests.verify(ref, pinned.bytes()).isValid()).isTrue();
  }

  @Test
  @DisplayName("§4.3 AC-10: producer helper reports an invalid id or number")
  void pinInvalid() {
    assertThat(Jcs.pin("not a uri", parse("{}")).violations())
        .extracting(Violation::code, Violation::pointer)
        .containsExactly(org.assertj.core.groups.Tuple.tuple(ViolationCode.INVALID_URI, "/id"));
    assertThat(Jcs.pin("https://example.org/a", parse("[0.5]")).violations())
        .extracting(Violation::code, Violation::pointer)
        .containsExactly(
            org.assertj.core.groups.Tuple.tuple(ViolationCode.NOT_CANONICALIZABLE, "/0"));
  }

  // ---------------------------------------------------------------- AC-11

  @Test
  @DisplayName("§4.3 AC-11: DIGEST_MISMATCH and NOT_CANONICALIZABLE code mapping")
  void codeMapping() {
    assertThat(ViolationCode.DIGEST_MISMATCH.specReasonCode()).contains("DIGEST_MISMATCH");
    assertThat(ViolationCode.NOT_CANONICALIZABLE.specReasonCode()).contains("INVALID_VALUE");
    assertThat(ViolationCode.INVALID_PATH.specReasonCode()).contains("INVALID_VALUE");
  }
}
