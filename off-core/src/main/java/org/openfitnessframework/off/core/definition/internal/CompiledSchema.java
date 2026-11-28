package org.openfitnessframework.off.core.definition.internal;

import com.networknt.schema.Error;
import com.networknt.schema.Schema;
import com.networknt.schema.SchemaLocation;
import com.networknt.schema.SchemaRegistry;
import com.networknt.schema.SchemaRegistryConfig;
import com.networknt.schema.SpecificationVersion;
import com.networknt.schema.path.NodePath;
import com.networknt.schema.path.PathType;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Objects;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonPointer;
import org.openfitnessframework.off.core.model.internal.SchemaCheck;
import tools.jackson.databind.JsonNode;

/**
 * A {@code parameterSchema} compiled once with networknt (JSON Schema draft 2020-12), without
 * remote loading (OFF 0.3 §7.1).
 *
 * <p>Immutable and safe to use from several threads after {@link #compile}.
 */
public final class CompiledSchema {

  /** Base location of every compiled schema; never dereferenced. */
  private static final String BASE = "urn:off-core:parameter-schema";

  private final Schema schema;

  private CompiledSchema(Schema schema) {
    this.schema = schema;
  }

  /**
   * Compiles a schema after checking that all its references stay inside it.
   *
   * <p>Violation codes: {@code UNRESOLVABLE_SCHEMA_REFERENCE} (at the offending member), {@code
   * RESOURCE_LIMIT} (nested too deep), {@code INVALID_SCHEMA} (networknt cannot compile it).
   *
   * @param parameterSchema the schema
   * @param pointer the pointer of the schema, for violations
   * @return the compiled schema or the violations
   */
  public static Validation<CompiledSchema> compile(JsonObject parameterSchema, String pointer) {
    List<Violation> references = SchemaReferences.check(parameterSchema, pointer);
    if (!references.isEmpty()) {
      return Validation.invalid(references);
    }
    JsonNode node = SchemaCheck.toJackson(parameterSchema);
    if (node == null) {
      return Validation.invalid(tooDeep(pointer, "parameterSchema"));
    }
    try {
      SchemaRegistryConfig config =
          SchemaRegistryConfig.builder()
              .locale(Locale.ENGLISH)
              .pathType(PathType.JSON_POINTER)
              .build();
      SchemaRegistry registry =
          SchemaRegistry.withDefaultDialect(
              SpecificationVersion.DRAFT_2020_12,
              builder ->
                  builder
                      .schemaRegistryConfig(config)
                      .schemaLoader(loader -> loader.fetchRemoteResources(false)));
      Schema schema = registry.getSchema(SchemaLocation.of(BASE), node);
      schema.initializeValidators();
      return Validation.valid(new CompiledSchema(schema));
    } catch (RuntimeException e) {
      return Validation.invalid(
          new Violation(
              ViolationCode.INVALID_SCHEMA,
              pointer,
              "parameterSchema cannot be compiled: " + e.getClass().getName()));
    }
  }

  /**
   * Validates an instance.
   *
   * <p>Violation codes: {@code SCHEMA_VIOLATION} at {@code pointer} plus the instance location of
   * each schema error, with the schema keyword location in the message; {@code RESOURCE_LIMIT} if
   * the instance is nested too deep. Ordered by pointer, then message.
   *
   * @param instance the instance, e.g. a record's {@code parameters}
   * @param pointer the pointer of the instance
   * @return the violations, empty if the instance is valid
   */
  public List<Violation> validate(JsonObject instance, String pointer) {
    JsonNode node = SchemaCheck.toJackson(instance);
    if (node == null) {
      return List.of(tooDeep(pointer, "parameters"));
    }
    List<Violation> violations = new ArrayList<>();
    for (Error error : schema.validate(node)) {
      violations.add(
          new Violation(
              ViolationCode.SCHEMA_VIOLATION,
              pointer + toPointer(error.getInstanceLocation()),
              "parameters do not satisfy parameterSchema: "
                  + error.getMessage()
                  + " (keyword "
                  + error.getKeyword()
                  + " at schema location "
                  + error.getSchemaLocation()
                  + ")"));
    }
    violations.sort(Comparator.comparing(Violation::pointer).thenComparing(Violation::message));
    return violations.stream().distinct().toList();
  }

  private static String toPointer(NodePath path) {
    String pointer = "";
    for (int i = 0; i < path.getNameCount(); i++) {
      Object element = Objects.requireNonNull(path.getElement(i), "path element");
      pointer =
          element instanceof Integer index
              ? JsonPointer.append(pointer, index)
              : JsonPointer.append(pointer, element.toString());
    }
    return pointer;
  }

  private static Violation tooDeep(String pointer, String what) {
    return new Violation(
        ViolationCode.RESOURCE_LIMIT,
        pointer,
        what + " is nested deeper than " + JsonLimits.DEFAULTS.maxDepth() + " levels");
  }
}
