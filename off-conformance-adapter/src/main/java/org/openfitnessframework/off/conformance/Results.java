package org.openfitnessframework.off.conformance;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;

/** JSON results: JCS bytes, or the same text indented for humans with {@code --pretty} (AC-6). */
final class Results {

  private static final String INDENT = "  ";

  private Results() {}

  /** JCS bytes of the tree (UTF-8, no BOM, no trailing newline), or its indented form. */
  static byte[] json(JsonValue tree, boolean pretty) {
    Validation<byte[]> jcs = Jcs.write(tree);
    if (!jcs.isValid()) {
      throw new IllegalStateException("the result cannot be written as JCS: " + jcs.violations());
    }
    return pretty ? pretty(jcs.value()) : jcs.value();
  }

  /**
   * Indents JCS text: member order and string escaping stay as in JCS; a newline and two spaces per
   * level after {@code [}, <code>{</code> and {@code ,}, a space after {@code :}; empty arrays and
   * objects stay {@code []} and <code>{}</code>.
   */
  static byte[] pretty(byte[] jcs) {
    String text = new String(jcs, StandardCharsets.UTF_8);
    StringBuilder out = new StringBuilder(text.length() * 2);
    int depth = 0;
    boolean inString = false;
    for (int i = 0; i < text.length(); i++) {
      char c = text.charAt(i);
      if (inString) {
        out.append(c);
        if (c == '\\') {
          out.append(text.charAt(++i));
        } else if (c == '"') {
          inString = false;
        }
        continue;
      }
      switch (c) {
        case '"' -> {
          inString = true;
          out.append(c);
        }
        case '{', '[' -> {
          char close = c == '{' ? '}' : ']';
          if (i + 1 < text.length() && text.charAt(i + 1) == close) {
            out.append(c).append(close);
            i++;
          } else {
            depth++;
            out.append(c);
            newline(out, depth);
          }
        }
        case '}', ']' -> {
          depth--;
          newline(out, depth);
          out.append(c);
        }
        case ',' -> {
          out.append(c);
          newline(out, depth);
        }
        case ':' -> out.append(": ");
        default -> out.append(c);
      }
    }
    return out.toString().getBytes(StandardCharsets.UTF_8);
  }

  private static void newline(StringBuilder out, int depth) {
    out.append('\n');
    for (int i = 0; i < depth; i++) {
      out.append(INDENT);
    }
  }

  /** An object with members in the given order (JCS sorts them on output). */
  static JsonObject object(Object... nameValuePairs) {
    Map<String, JsonValue> members = new LinkedHashMap<>();
    for (int i = 0; i < nameValuePairs.length; i += 2) {
      members.put((String) nameValuePairs[i], (JsonValue) nameValuePairs[i + 1]);
    }
    return new JsonObject(members);
  }

  /** An array of strings. */
  static JsonArray strings(List<String> values) {
    List<JsonValue> elements = new ArrayList<>();
    for (String value : values) {
      elements.add(new JsonString(value));
    }
    return new JsonArray(elements);
  }
}
