package org.openfitnessframework.off.core.model.internal;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SpecificationVersion;
import java.math.BigDecimal;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonBoolean;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonNumber;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.JsonNodeFactory;
import tools.jackson.databind.node.ObjectNode;

/**
 * Checks that a JSON object is a valid JSON Schema draft 2020-12 document (§7.1 {@code
 * parameterSchema}).
 *
 * <p>The object is validated as an instance of the 2020-12 metaschema that ships inside the
 * networknt library. Its own {@code $ref}s are plain data here and are never resolved. The schema
 * loader is built with remote fetching off, so the metaschema itself is read from the classpath and
 * no network access happens.
 */
public final class SchemaCheck {

  /** The identifier of the draft 2020-12 metaschema. */
  static final String METASCHEMA = SpecificationVersion.DRAFT_2020_12.getDialectId();

  private SchemaCheck() {}

  /** Holds the compiled metaschema; created once, read-only afterwards. */
  private static final class Holder {
    private static final Schema METASCHEMA_SCHEMA = load();

    private static Schema load() {
      SchemaRegistry registry =
          SchemaRegistry.withDefaultDialect(
              SpecificationVersion.DRAFT_2020_12,
              builder -> builder.schemaLoader(loader -> loader.fetchRemoteResources(false)));
      Schema schema = registry.getSchema(SchemaLocation.of(METASCHEMA));
      schema.initializeValidators();
      return schema;
    }
  }

  /**
   * Checks a schema document.
   *
   * @param schema the document
   * @param pointer its pointer
   * @return the violation, or {@code null} if the document is valid
   */
  static @Nullable Violation check(JsonObject schema, String pointer) {
    JsonNode node;
    try {
      node = toJackson(schema, 0);
    } catch (TooDeep e) {
      return new Violation(
          ViolationCode.RESOURCE_LIMIT,
          pointer,
          "parameterSchema is nested deeper than " + JsonLimits.DEFAULTS.maxDepth() + " levels");
    } catch (NumberFormatException e) {
      return new Violation(
          ViolationCode.INVALID_SCHEMA,
          pointer,
          "parameterSchema contains a number that cannot be processed: " + e.getMessage());
    }
    List<Error> errors = new ArrayList<>(Holder.METASCHEMA_SCHEMA.validate(node));
    if (errors.isEmpty()) {
      return null;
    }
    errors.sort(
        Comparator.comparing((Error e) -> String.valueOf(e.getInstanceLocation()))
            .thenComparing(e -> String.valueOf(e.getSchemaLocation()))
            .thenComparing(e -> String.valueOf(e.getKeyword())));
    Error first = errors.get(0);
    return new Violation(
        ViolationCode.INVALID_SCHEMA,
        pointer,
        "parameterSchema is not a valid JSON Schema draft 2020-12 document: keyword "
            + first.getKeyword()
            + " fails at instance location "
            + first.getInstanceLocation()
            + " (metaschema location "
            + first.getSchemaLocation()
            + ")"
            + (errors.size() > 1 ? ", " + (errors.size() - 1) + " more problem(s)" : ""));
  }

  /**
   * Converts a JSON tree to a Jackson tree for networknt, exactly (numbers as {@code BigInteger} or
   * {@code BigDecimal}).
   *
   * @param value the JSON tree
   * @return the Jackson tree, or {@code null} if the tree is nested deeper than the default reader
   *     depth limit
   */
  public static @Nullable JsonNode toJackson(JsonValue value) {
    try {
      return toJackson(value, 0);
    } catch (TooDeep e) {
      return null;
    }
  }

  /** Signals a tree deeper than the default reader depth limit. */
  private static final class TooDeep extends RuntimeException {
    private static final long serialVersionUID = 1L;

    TooDeep() {
      super(null, null, false, false);
    }
  }

  private static JsonNode toJackson(JsonValue value, int depth) {
    if (depth > JsonLimits.DEFAULTS.maxDepth()) {
      throw new TooDeep();
    }
    JsonNodeFactory f = JsonNodeFactory.instance;
    if (value instanceof JsonObject o) {
      ObjectNode node = f.objectNode();
      for (Map.Entry<String, JsonValue> member : o.members().entrySet()) {
        node.set(member.getKey(), toJackson(member.getValue(), depth + 1));
      }
      return node;
    }
    if (value instanceof JsonArray a) {
      ArrayNode node = f.arrayNode();
      for (JsonValue element : a.elements()) {
        node.add(toJackson(element, depth + 1));
      }
      return node;
    }
    if (value instanceof JsonString s) {
      return f.stringNode(s.value());
    }
    if (value instanceof JsonBoolean b) {
      return f.booleanNode(b.value());
    }
    if (value instanceof JsonNumber n) {
      return n.isPlainInteger()
          ? f.numberNode(new BigInteger(n.text()))
          : f.numberNode(new BigDecimal(n.text()));
    }
    return f.nullNode();
  }
}
