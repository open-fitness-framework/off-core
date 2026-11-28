package org.openfitnessframework.off.core.model.internal;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;

/**
 * Orders violations by the document position of their pointer in one JSON tree (pre-order: an
 * object before its members, members in document order, array elements by index), then by code
 * name.
 *
 * <p>An instance belongs to one sort of one tree; it caches member positions and is not shared.
 */
final class DocumentOrder implements Comparator<Violation> {

  private final JsonValue root;
  private final IdentityHashMap<JsonObject, Map<String, Integer>> memberIndex =
      new IdentityHashMap<>();

  private DocumentOrder(JsonValue root) {
    this.root = root;
  }

  /**
   * Sorts violations in place (stable).
   *
   * @param root the tree the pointers refer to
   * @param violations the violations
   */
  static void sort(JsonValue root, List<Violation> violations) {
    if (violations.size() > 1) {
      violations.sort(new DocumentOrder(root));
    }
  }

  @Override
  public int compare(Violation a, Violation b) {
    int byPosition = comparePointers(a.pointer(), b.pointer());
    return byPosition != 0 ? byPosition : Violation.BY_CODE.compare(a, b);
  }

  private int comparePointers(String a, String b) {
    if (a.equals(b)) {
      return 0;
    }
    List<String> ta = tokens(a);
    List<String> tb = tokens(b);
    @Nullable JsonValue node = root;
    int common = Math.min(ta.size(), tb.size());
    for (int i = 0; i < common; i++) {
      String x = ta.get(i);
      String y = tb.get(i);
      if (!x.equals(y)) {
        int px = position(node, x);
        int py = position(node, y);
        return px != py ? Integer.compare(px, py) : x.compareTo(y);
      }
      node = child(node, x);
    }
    return Integer.compare(ta.size(), tb.size());
  }

  private int position(@Nullable JsonValue node, String token) {
    if (node instanceof JsonObject object) {
      Map<String, Integer> index =
          memberIndex.computeIfAbsent(
              object,
              o -> {
                Map<String, Integer> m = new HashMap<>();
                for (String name : o.members().keySet()) {
                  m.put(name, m.size());
                }
                return m;
              });
      Integer position = index.get(token);
      return position == null ? Integer.MAX_VALUE : position;
    }
    if (node instanceof JsonArray) {
      return arrayIndex(token);
    }
    return Integer.MAX_VALUE;
  }

  private static @Nullable JsonValue child(@Nullable JsonValue node, String token) {
    if (node instanceof JsonObject object) {
      return object.members().get(token);
    }
    if (node instanceof JsonArray array) {
      int index = arrayIndex(token);
      return index < array.elements().size() ? array.elements().get(index) : null;
    }
    return null;
  }

  private static int arrayIndex(String token) {
    if (token.isEmpty() || token.length() > 9) {
      return Integer.MAX_VALUE;
    }
    for (int i = 0; i < token.length(); i++) {
      if (token.charAt(i) < '0' || token.charAt(i) > '9') {
        return Integer.MAX_VALUE;
      }
    }
    return Integer.parseInt(token);
  }

  private static List<String> tokens(String pointer) {
    List<String> tokens = new ArrayList<>();
    if (pointer.isEmpty()) {
      return tokens;
    }
    int start = 1;
    while (true) {
      int slash = pointer.indexOf('/', start);
      String raw = slash < 0 ? pointer.substring(start) : pointer.substring(start, slash);
      tokens.add(raw.replace("~1", "/").replace("~0", "~"));
      if (slash < 0) {
        return tokens;
      }
      start = slash + 1;
    }
  }
}
