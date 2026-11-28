package org.openfitnessframework.off.core.model.internal;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.ValueRange;
import org.openfitnessframework.off.core.value.ComparisonOperator;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.TypedValues;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * Structural checks of assertion definitions (§7.1).
 *
 * <p>Checks that need a record or requirement (parameters against {@code parameterSchema}, value
 * type and unit of records and expected values) belong to PROJ-7. Unknown members are rejected
 * except inside {@code parameterSchema} (<a
 * href="https://github.com/open-fitness-framework/off-specification/issues/10">off-specification#10</a>).
 */
public final class DefinitionReader {

  private DefinitionReader() {}

  /**
   * Reads an assertion definition (§7.1).
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the definition, or {@code null}
   */
  public static @Nullable AssertionDefinition readDefinition(
      ReportReader r, JsonValue node, String pointer) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(
        o,
        pointer,
        List.of(
            "specVersion",
            "type",
            "id",
            "version",
            "kind",
            "name",
            "assessedProperty",
            "parameterSchema",
            "interpretation",
            "indeterminateCases"),
        List.of("valueType", "unit", "range", "requiredDetails", "dependencies", "dimension"));
    r.header(o, pointer, "AssertionDefinition");
    String id = r.absoluteUri(o, pointer, "id");
    String version = r.nonEmptyString(o, pointer, "version");
    RecordKind kind =
        r.enumValue(o, pointer, "kind", RecordKind::fromSpecName, "test, measurement");
    String name = r.nonEmptyString(o, pointer, "name");
    String assessedProperty = r.nonEmptyString(o, pointer, "assessedProperty");
    JsonObject parameterSchema = parameterSchema(r, o, pointer);
    String interpretation = r.nonEmptyString(o, pointer, "interpretation");
    List<String> indeterminateCases =
        r.list(o, pointer, "indeterminateCases", false, false, ReportReader::stringElement);

    boolean hasValueType = o.members().containsKey("valueType");
    boolean hasUnit = o.members().containsKey("unit");
    boolean hasRange = o.members().containsKey("range");
    boolean checkValueType = hasValueType;
    boolean checkUnit = hasUnit;
    boolean checkRange = hasRange;
    if (kind == RecordKind.TEST) {
      // §7.1: valueType, unit and range belong to measurements only
      for (String member : List.of("valueType", "unit", "range")) {
        if (o.members().containsKey(member)) {
          formMismatch(r, ReportReader.at(pointer, member), "a test definition has no " + member);
        }
      }
      checkValueType = false;
      checkUnit = false;
      checkRange = false;
    } else if (kind == RecordKind.MEASUREMENT && !hasValueType) {
      formMismatch(r, pointer, "a measurement definition needs valueType");
    }
    ValueType valueType =
        checkValueType
            ? r.enumValue(
                o,
                pointer,
                "valueType",
                ValueType::fromSpecName,
                "boolean, decimal, integer, string, iri")
            : null;
    if (valueType != null) {
      if (valueType.isNumeric() && !hasUnit) {
        formMismatch(r, pointer, "valueType " + valueType.specName() + " needs unit");
      } else if (!valueType.isNumeric() && hasUnit) {
        formMismatch(
            r,
            ReportReader.at(pointer, "unit"),
            "valueType " + valueType.specName() + " has no unit");
        checkUnit = false;
      }
      if (!valueType.isNumeric() && hasRange) {
        formMismatch(
            r,
            ReportReader.at(pointer, "range"),
            "valueType " + valueType.specName() + " has no range");
        checkRange = false;
      }
    }
    String unit = checkUnit ? r.absoluteUri(o, pointer, "unit") : null;
    ValueRange range =
        checkRange
            ? r.child(
                o, pointer, "range", (reader, n, p) -> readRange(reader, n, p, valueType, unit))
            : null;
    Map<String, String> requiredDetails = requiredDetails(r, o, pointer);
    List<ArtifactRef> dependencies =
        r.list(o, pointer, "dependencies", false, false, ReportReader::readArtifactRef);
    String dimension = r.absoluteUri(o, pointer, "dimension");
    return r.ok(start)
        ? new AssertionDefinition(
            Objects.requireNonNull(id),
            Objects.requireNonNull(version),
            Objects.requireNonNull(kind),
            Objects.requireNonNull(name),
            Objects.requireNonNull(assessedProperty),
            Objects.requireNonNull(parameterSchema),
            Objects.requireNonNull(interpretation),
            Objects.requireNonNull(indeterminateCases),
            valueType,
            unit,
            range,
            requiredDetails,
            dependencies,
            dimension)
        : null;
  }

  private static void formMismatch(ReportReader r, String pointer, String message) {
    r.add(ViolationCode.DEFINITION_FORM_MISMATCH, pointer, message);
  }

  private static @Nullable JsonObject parameterSchema(
      ReportReader r, JsonObject o, String pointer) {
    JsonValue v = o.members().get("parameterSchema");
    if (v == null) {
      return null;
    }
    String schemaPointer = ReportReader.at(pointer, "parameterSchema");
    if (!(v instanceof JsonObject schema)) {
      r.wrongType(schemaPointer, "a JSON Schema object", v);
      return null;
    }
    Violation problem = SchemaCheck.check(schema, schemaPointer);
    if (problem != null) {
      r.out.add(problem);
      return null;
    }
    return schema;
  }

  private static @Nullable Map<String, String> requiredDetails(
      ReportReader r, JsonObject o, String pointer) {
    JsonValue v = o.members().get("requiredDetails");
    if (v == null) {
      return null;
    }
    String detailsPointer = ReportReader.at(pointer, "requiredDetails");
    if (!(v instanceof JsonObject details)) {
      r.wrongType(detailsPointer, "an object", v);
      return null;
    }
    Map<String, String> map = new LinkedHashMap<>();
    for (Map.Entry<String, JsonValue> member : details.members().entrySet()) {
      if (member.getValue() instanceof JsonString s) {
        map.put(member.getKey(), s.value());
      } else {
        r.wrongType(
            ReportReader.at(detailsPointer, member.getKey()),
            "a description string",
            member.getValue());
      }
    }
    return map;
  }

  /**
   * Reads a range on its own (§7.1): bounds are numeric typed values of the same type and unit.
   *
   * @param r the reader
   * @param node the node
   * @param pointer its pointer
   * @return the range, or {@code null}
   */
  public static @Nullable ValueRange readRange(ReportReader r, JsonValue node, String pointer) {
    return readRange(r, node, pointer, null, null);
  }

  /**
   * Reads a range; with a known value type, each bound must have that type and the definition's
   * unit, otherwise the bounds must be numeric and agree with each other.
   */
  private static @Nullable ValueRange readRange(
      ReportReader r,
      JsonValue node,
      String pointer,
      @Nullable ValueType valueType,
      @Nullable String unit) {
    int start = r.out.size();
    JsonObject o = r.object(node, pointer);
    if (o == null) {
      return null;
    }
    r.members(o, pointer, ReportReader.NONE, List.of("minimum", "maximum"));
    TypedValue minimum = bound(r, o, pointer, "minimum", valueType, unit, null);
    TypedValue maximum = bound(r, o, pointer, "maximum", valueType, unit, minimum);
    if (minimum != null && maximum != null) {
      Validation<Boolean> greater =
          TypedValues.compare(minimum, ComparisonOperator.GT, maximum, pointer);
      if (greater.isValid() && greater.value()) {
        r.add(
            ViolationCode.INVALID_RANGE,
            pointer,
            "minimum " + minimum.value() + " is greater than maximum " + maximum.value());
      }
    }
    return r.ok(start) ? new ValueRange(minimum, maximum) : null;
  }

  /** Reads one bound; returns it only if it fits the definition (or the other bound). */
  private static @Nullable TypedValue bound(
      ReportReader r,
      JsonObject o,
      String pointer,
      String name,
      @Nullable ValueType valueType,
      @Nullable String unit,
      @Nullable TypedValue other) {
    TypedValue value = r.typedValue(o, pointer, name);
    if (value == null) {
      return null;
    }
    String at = ReportReader.at(pointer, name);
    String problem = null;
    if (valueType != null) {
      if (value.type() != valueType) {
        problem = "range " + name + " must be of type " + valueType.specName();
      } else if (unit != null && !unit.equals(value.unit())) {
        problem = "range " + name + " must have the definition's unit " + unit;
      }
    } else if (!value.type().isNumeric()) {
      problem = "range " + name + " must be decimal or integer";
    } else if (other != null
        && (other.type() != value.type() || !Objects.equals(other.unit(), value.unit()))) {
      problem = "range " + name + " must have the type and unit of minimum";
    }
    if (problem != null) {
      formMismatch(r, at, problem);
      return null;
    }
    return value;
  }
}
