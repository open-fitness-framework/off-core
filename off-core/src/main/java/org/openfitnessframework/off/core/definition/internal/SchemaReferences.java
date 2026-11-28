package org.openfitnessframework.off.core.definition.internal;

import java.io.ByteArrayOutputStream;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Finds references in a {@code parameterSchema} that cannot be resolved inside the schema itself
 * (OFF 0.3 §7.1; JSON Schema draft 2020-12).
 *
 * <p>A {@code $ref} or {@code $dynamicRef} is resolvable only if it is a fragment of the same
 * document: {@code ""}, {@code #}, {@code #/json/pointer} naming an existing value, or {@code
 * #name} matching an {@code $anchor} or {@code $dynamicAnchor}. {@code $schema} must be the draft
 * 2020-12 dialect. Values of {@code const}, {@code enum}, {@code default} and {@code examples} are
 * data and are not searched. Nothing is ever loaded.
 */
public final class SchemaReferences {

  /** The draft 2020-12 dialect, the only one off-core uses. */
  static final String DIALECT = "https://json-schema.org/draft/2020-12/schema";

  private static final Set<String> DATA_KEYWORDS = Set.of("const", "enum", "default", "examples");

  private static final Set<String> SCHEMA_MAPS =
      Set.of("properties", "patternProperties", "$defs", "definitions", "dependentSchemas");

  private SchemaReferences() {}

  /**
   * Checks the references of a schema.
   *
   * @param schema the schema document
   * @param pointer the pointer of the schema, prefixed to every violation
   * @return one {@code UNRESOLVABLE_SCHEMA_REFERENCE} per offending member, in document order
   */
  public static List<Violation> check(JsonObject schema, String pointer) {
    Set<String> anchors = new HashSet<>();
    collectAnchors(schema, anchors);
    List<Violation> violations = new ArrayList<>();
    walkSchema(schema, schema, anchors, pointer, violations);
    return violations;
  }

  private static void collectAnchors(JsonValue value, Set<String> anchors) {
    if (value instanceof JsonObject o) {
      for (Map.Entry<String, JsonValue> member : o.members().entrySet()) {
        String name = member.getKey();
        if ((name.equals("$anchor") || name.equals("$dynamicAnchor"))
            && member.getValue() instanceof JsonString s) {
          anchors.add(s.value());
        } else if (!DATA_KEYWORDS.contains(name)) {
          collectAnchors(member.getValue(), anchors);
        }
      }
    } else if (value instanceof JsonArray a) {
      for (JsonValue element : a.elements()) {
        collectAnchors(element, anchors);
      }
    }
  }

  /** Walks a value in schema position (object or boolean). */
  private static void walkSchema(
      JsonValue value,
      JsonObject root,
      Set<String> anchors,
      String pointer,
      List<Violation> violations) {
    if (!(value instanceof JsonObject o)) {
      return;
    }
    for (Map.Entry<String, JsonValue> member : o.members().entrySet()) {
      String name = member.getKey();
      JsonValue child = member.getValue();
      String childPointer = JsonPointer.append(pointer, name);
      switch (name) {
        case "$ref", "$dynamicRef" -> {
          if (child instanceof JsonString s && !resolvable(s.value(), root, anchors)) {
            violations.add(
                new Violation(
                    ViolationCode.UNRESOLVABLE_SCHEMA_REFERENCE,
                    childPointer,
                    name
                        + " \""
                        + s.value()
                        + "\" cannot be resolved inside the schema; off-core never loads"
                        + " remote or external schema resources"));
          }
        }
        case "$schema" -> {
          if (child instanceof JsonString s && !isDialect(s.value())) {
            violations.add(
                new Violation(
                    ViolationCode.UNRESOLVABLE_SCHEMA_REFERENCE,
                    childPointer,
                    "$schema \""
                        + s.value()
                        + "\" is not the JSON Schema draft 2020-12 dialect; no other metaschema"
                        + " is loaded"));
          }
        }
        default -> {
          if (DATA_KEYWORDS.contains(name)) {
            continue;
          }
          if (SCHEMA_MAPS.contains(name) && child instanceof JsonObject map) {
            for (Map.Entry<String, JsonValue> sub : map.members().entrySet()) {
              walkSchema(
                  sub.getValue(),
                  root,
                  anchors,
                  JsonPointer.append(childPointer, sub.getKey()),
                  violations);
            }
          } else {
            walkAny(child, root, anchors, childPointer, violations);
          }
        }
      }
    }
  }

  /** Walks a keyword value of any shape: objects are schemas, arrays hold schemas. */
  private static void walkAny(
      JsonValue value,
      JsonObject root,
      Set<String> anchors,
      String pointer,
      List<Violation> violations) {
    if (value instanceof JsonObject) {
      walkSchema(value, root, anchors, pointer, violations);
    } else if (value instanceof JsonArray a) {
      for (int i = 0; i < a.elements().size(); i++) {
        walkAny(a.elements().get(i), root, anchors, JsonPointer.append(pointer, i), violations);
      }
    }
  }

  private static boolean isDialect(String value) {
    return value.equals(DIALECT) || value.equals(DIALECT + "#");
  }

  private static boolean resolvable(String ref, JsonObject root, Set<String> anchors) {
    if (ref.isEmpty() || ref.equals("#")) {
      return true;
    }
    if (ref.charAt(0) != '#') {
      return false;
    }
    String fragment = percentDecode(ref.substring(1));
    if (fragment == null) {
      return false;
    }
    if (fragment.startsWith("/")) {
      return Pointers.exists(root, fragment);
    }
    return anchors.contains(fragment);
  }

  /** Decodes {@code %XX} escapes as UTF-8; {@code null} if malformed. */
  private static @Nullable String percentDecode(String s) {
    if (s.indexOf('%') < 0) {
      return s;
    }
    ByteArrayOutputStream out = new ByteArrayOutputStream();
    for (int i = 0; i < s.length(); i++) {
      char c = s.charAt(i);
      if (c == '%') {
        if (i + 2 >= s.length()) {
          return null;
        }
        int hi = Character.digit(s.charAt(i + 1), 16);
        int lo = Character.digit(s.charAt(i + 2), 16);
        if (hi < 0 || lo < 0) {
          return null;
        }
        out.write(hi * 16 + lo);
        i += 2;
      } else {
        int end = s.indexOf('%', i);
        String run = s.substring(i, end < 0 ? s.length() : end);
        byte[] bytes = run.getBytes(StandardCharsets.UTF_8);
        out.write(bytes, 0, bytes.length);
        i += run.length() - 1;
      }
    }
    try {
      return StandardCharsets.UTF_8
          .newDecoder()
          .onMalformedInput(CodingErrorAction.REPORT)
          .onUnmappableCharacter(CodingErrorAction.REPORT)
          .decode(ByteBuffer.wrap(out.toByteArray()))
          .toString();
    } catch (CharacterCodingException e) {
      return null;
    }
  }
}
