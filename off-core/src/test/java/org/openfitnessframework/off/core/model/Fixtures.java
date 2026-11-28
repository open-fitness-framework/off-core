package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;

/** Test fixtures: the Appendix A.2 credential and helpers to change single members. */
final class Fixtures {

  /** Pointer of the report body inside the credential. */
  static final String BODY = "/credentialSubject/offReport";

  private Fixtures() {}

  static byte[] a2Bytes() {
    try (InputStream in =
        Objects.requireNonNull(
            Fixtures.class.getResourceAsStream("/spec/a2-report-credential.json"))) {
      return in.readAllBytes();
    } catch (IOException e) {
      throw new UncheckedIOException(e);
    }
  }

  /** The credential payload of Appendix A.2. */
  static JsonObject a2() {
    return (JsonObject) OffJson.parse(a2Bytes()).value();
  }

  /** The report body of Appendix A.2. */
  static JsonObject a2Body() {
    return (JsonObject) get(a2(), BODY);
  }

  /** Parses JSON text. */
  static JsonValue json(String text) {
    return OffJson.parse(text.getBytes(StandardCharsets.UTF_8)).value();
  }

  static JsonValue get(JsonValue root, String pointer) {
    JsonValue current = root;
    for (String token : tokens(pointer)) {
      current =
          current instanceof JsonObject o
              ? Objects.requireNonNull(o.members().get(token), token)
              : ((JsonArray) current).elements().get(Integer.parseInt(token));
    }
    return current;
  }

  /** Returns a copy with the value at the pointer replaced or added. */
  static JsonValue with(JsonValue root, String pointer, JsonValue value) {
    return update(root, tokens(pointer), 0, value);
  }

  /** Returns a copy with the value at the pointer set from JSON text. */
  static JsonValue with(JsonValue root, String pointer, String jsonText) {
    return with(root, pointer, json(jsonText));
  }

  /** Returns a copy without the member or element at the pointer. */
  static JsonValue without(JsonValue root, String pointer) {
    return update(root, tokens(pointer), 0, null);
  }

  private static JsonValue update(
      JsonValue node, List<String> tokens, int index, @Nullable JsonValue value) {
    String token = tokens.get(index);
    boolean last = index == tokens.size() - 1;
    if (node instanceof JsonObject o) {
      Map<String, JsonValue> members = new LinkedHashMap<>(o.members());
      if (last) {
        if (value == null) {
          members.remove(token);
        } else {
          members.put(token, value);
        }
      } else {
        members.put(
            token, update(Objects.requireNonNull(members.get(token)), tokens, index + 1, value));
      }
      return new JsonObject(members);
    }
    List<JsonValue> elements = new ArrayList<>(((JsonArray) node).elements());
    int i = Integer.parseInt(token);
    if (last) {
      if (value == null) {
        elements.remove(i);
      } else if (i == elements.size()) {
        elements.add(value);
      } else {
        elements.set(i, value);
      }
    } else {
      elements.set(i, update(elements.get(i), tokens, index + 1, value));
    }
    return new JsonArray(elements);
  }

  private static List<String> tokens(String pointer) {
    List<String> tokens = new ArrayList<>();
    if (pointer.isEmpty()) {
      return tokens;
    }
    for (String raw : pointer.substring(1).split("/", -1)) {
      tokens.add(raw.replace("~1", "/").replace("~0", "~"));
    }
    return tokens;
  }

  /** The (code, pointer) pairs of a result, in order. */
  static List<String> codes(Validation<?> result) {
    List<String> list = new ArrayList<>();
    for (Violation v : result.violations()) {
      list.add(v.code() + " " + v.pointer());
    }
    return list;
  }

  static String v(ViolationCode code, String pointer) {
    return code + " " + pointer;
  }

  /** Asserts that reading the credential gives exactly these violations, in this order. */
  static void assertCredential(JsonValue credential, String... expected) {
    assertThat(codes(FitnessReportCredential.read(credential))).containsExactly(expected);
  }

  /** Asserts that reading the body gives exactly these violations, in this order. */
  static void assertBody(JsonValue body, String... expected) {
    assertThat(codes(FitnessReport.read(body))).containsExactly(expected);
  }
}
