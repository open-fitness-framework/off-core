package org.openfitnessframework.off.core.definition.internal;

import java.util.ArrayList;
import java.util.List;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;

/** Resolves JSON Pointers (RFC 6901) against JSON trees. */
public final class Pointers {

  private Pointers() {}

  /**
   * Tells whether a pointer refers to an existing value of a tree.
   *
   * @param root the tree
   * @param pointer the pointer, {@code ""} for the root
   * @return {@code true} if the pointer is well-formed and the value exists
   */
  public static boolean exists(JsonValue root, String pointer) {
    return resolve(root, pointer) != null;
  }

  /**
   * Resolves a pointer.
   *
   * @param root the tree
   * @param pointer the pointer, {@code ""} for the root
   * @return the value, or {@code null} if the pointer is malformed or the value does not exist
   */
  public static @Nullable JsonValue resolve(JsonValue root, String pointer) {
    List<String> tokens = tokens(pointer);
    if (tokens == null) {
      return null;
    }
    JsonValue current = root;
    for (String token : tokens) {
      if (current instanceof JsonObject o) {
        JsonValue next = o.members().get(token);
        if (next == null) {
          return null;
        }
        current = next;
      } else if (current instanceof JsonArray a) {
        int index = index(token);
        if (index < 0 || index >= a.elements().size()) {
          return null;
        }
        current = a.elements().get(index);
      } else {
        return null;
      }
    }
    return current;
  }

  /** Splits and unescapes a pointer; {@code null} if malformed. */
  private static @Nullable List<String> tokens(String pointer) {
    List<String> tokens = new ArrayList<>();
    if (pointer.isEmpty()) {
      return tokens;
    }
    if (pointer.charAt(0) != '/') {
      return null;
    }
    for (String raw : pointer.substring(1).split("/", -1)) {
      StringBuilder token = new StringBuilder();
      for (int i = 0; i < raw.length(); i++) {
        char c = raw.charAt(i);
        if (c == '~') {
          char next = i + 1 < raw.length() ? raw.charAt(i + 1) : ' ';
          if (next == '0') {
            token.append('~');
          } else if (next == '1') {
            token.append('/');
          } else {
            return null;
          }
          i++;
        } else {
          token.append(c);
        }
      }
      tokens.add(token.toString());
    }
    return tokens;
  }

  /** Parses an array index token (digits, no leading zero); -1 if invalid. */
  private static int index(String token) {
    if (token.isEmpty() || token.length() > 9 || (token.length() > 1 && token.charAt(0) == '0')) {
      return -1;
    }
    for (int i = 0; i < token.length(); i++) {
      char c = token.charAt(i);
      if (c < '0' || c > '9') {
        return -1;
      }
    }
    return Integer.parseInt(token);
  }
}
