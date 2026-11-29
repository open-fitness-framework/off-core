package org.openfitnessframework.off.core.model;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonLimits;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.internal.ArtifactWriter;
import org.openfitnessframework.off.core.model.internal.DefinitionReader;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * An assertion definition document (OFF 0.3 §7.1).
 *
 * <p>{@code specVersion} and {@code type} are fixed and not stored. {@code parameterSchema} is
 * checked against the draft 2020-12 metaschema; no {@code $ref} is resolved and nothing is loaded
 * from the network.
 *
 * <p>Violation codes of {@link #read} and {@link Builder#build}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code SPEC_VERSION_MISMATCH}, {@code
 * INVALID_ENUM_VALUE} (also for another {@code type}), {@code INVALID_VALUE}, {@code INVALID_URI},
 * {@code DEFINITION_FORM_MISMATCH}, {@code INVALID_RANGE}, {@code INVALID_SCHEMA}, {@code
 * RESOURCE_LIMIT}, the typed value codes of PROJ-3, and the codes of {@link ArtifactRef}.
 *
 * @param id the definition identity, an absolute URI
 * @param version the immutable version, non-empty
 * @param kind {@code test} or {@code measurement}
 * @param name the readable name, non-empty
 * @param assessedProperty the property or event assessed, non-empty
 * @param parameterSchema the JSON Schema (draft 2020-12) for {@code parameters}
 * @param interpretation the interpretation, non-empty
 * @param indeterminateCases the indeterminate cases, may be empty
 * @param valueType the value type; required for a measurement, absent for a test
 * @param unit the unit URI; required for {@code decimal} and {@code integer}, otherwise absent
 * @param range the optional inclusive range of a numeric measurement; its bounds are value strings
 *     of {@code valueType} ({@code INVALID_DECIMAL} / {@code INVALID_INTEGER_STRING} otherwise)
 * @param requiredDetails optional required {@code details} members with their descriptions
 * @param dependencies optional semantically relevant dependencies
 * @param dimension optional DQV dimension URI
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1</a>
 */
public record AssertionDefinition(
    String id,
    String version,
    RecordKind kind,
    String name,
    String assessedProperty,
    JsonObject parameterSchema,
    String interpretation,
    List<String> indeterminateCases,
    @Nullable ValueType valueType,
    @Nullable String unit,
    @Nullable ValueRange range,
    @Nullable Map<String, String> requiredDetails,
    @Nullable List<ArtifactRef> dependencies,
    @Nullable String dimension)
    implements JsonConvertible {

  /**
   * Creates the object; prefer {@link #builder()}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the components break a rule of §7.1
   */
  public AssertionDefinition {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(version, "version");
    Objects.requireNonNull(kind, "kind");
    Objects.requireNonNull(name, "name");
    Objects.requireNonNull(assessedProperty, "assessedProperty");
    Objects.requireNonNull(parameterSchema, "parameterSchema");
    Objects.requireNonNull(interpretation, "interpretation");
    indeterminateCases =
        List.copyOf(Objects.requireNonNull(indeterminateCases, "indeterminateCases"));
    requiredDetails = requiredDetails == null ? null : copy(requiredDetails);
    dependencies = dependencies == null ? null : List.copyOf(dependencies);
    ReportReader.require(
        ArtifactWriter.assertionDefinition(
            id,
            version,
            kind,
            name,
            assessedProperty,
            parameterSchema,
            interpretation,
            indeterminateCases,
            valueType,
            unit,
            range,
            requiredDetails,
            dependencies,
            dimension),
        DefinitionReader::readDefinition,
        "AssertionDefinition");
  }

  /**
   * Starts a builder.
   *
   * @return an empty builder
   */
  public static Builder builder() {
    return new Builder();
  }

  /**
   * Reads the JSON form; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the model object or all violations
   */
  public static Validation<AssertionDefinition> read(JsonValue json) {
    return ReportReader.read(json, DefinitionReader::readDefinition);
  }

  /**
   * Reads from JSON bytes with the strict reader and default limits.
   *
   * @param bytes the document bytes
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<AssertionDefinition> read(byte[] bytes) {
    return read(bytes, JsonLimits.DEFAULTS);
  }

  /**
   * Reads from JSON bytes with the strict reader and the given limits.
   *
   * @param bytes the document bytes
   * @param limits the reader limits
   * @return the model object or all violations (reader violations if the bytes are not valid JSON)
   */
  public static Validation<AssertionDefinition> read(byte[] bytes, JsonLimits limits) {
    Validation<JsonValue> tree = OffJson.parse(bytes, limits);
    return tree.isValid() ? read(tree.value()) : Validation.invalid(tree.violations());
  }

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ArtifactWriter.assertionDefinition(
        id,
        version,
        kind,
        name,
        assessedProperty,
        parameterSchema,
        interpretation,
        indeterminateCases,
        valueType,
        unit,
        range,
        requiredDetails,
        dependencies,
        dimension);
  }

  /** Copies a map, keeping its order. */
  private static Map<String, String> copy(Map<String, String> map) {
    Map<String, String> copy = new LinkedHashMap<>();
    map.forEach(
        (k, v) -> copy.put(Objects.requireNonNull(k, "key"), Objects.requireNonNull(v, "value")));
    return Collections.unmodifiableMap(copy);
  }

  /**
   * Builds {@link AssertionDefinition} objects; unset members are absent and reported exactly like
   * missing JSON members.
   */
  public static final class Builder {
    private @Nullable String id;
    private @Nullable String version;
    private @Nullable RecordKind kind;
    private @Nullable String name;
    private @Nullable String assessedProperty;
    private @Nullable JsonObject parameterSchema;
    private @Nullable String interpretation;
    private @Nullable List<String> indeterminateCases;
    private @Nullable ValueType valueType;
    private @Nullable String unit;
    private @Nullable ValueRange range;
    private @Nullable Map<String, String> requiredDetails;
    private @Nullable List<ArtifactRef> dependencies;
    private @Nullable String dimension;

    private Builder() {}

    /**
     * Sets {@code id}.
     *
     * @param id the value, {@code null} for absent
     * @return this builder
     */
    public Builder id(@Nullable String id) {
      this.id = id;
      return this;
    }

    /**
     * Sets {@code version}.
     *
     * @param version the value, {@code null} for absent
     * @return this builder
     */
    public Builder version(@Nullable String version) {
      this.version = version;
      return this;
    }

    /**
     * Sets {@code kind}.
     *
     * @param kind the value, {@code null} for absent
     * @return this builder
     */
    public Builder kind(@Nullable RecordKind kind) {
      this.kind = kind;
      return this;
    }

    /**
     * Sets {@code name}.
     *
     * @param name the value, {@code null} for absent
     * @return this builder
     */
    public Builder name(@Nullable String name) {
      this.name = name;
      return this;
    }

    /**
     * Sets {@code assessedProperty}.
     *
     * @param assessedProperty the value, {@code null} for absent
     * @return this builder
     */
    public Builder assessedProperty(@Nullable String assessedProperty) {
      this.assessedProperty = assessedProperty;
      return this;
    }

    /**
     * Sets {@code parameterSchema}.
     *
     * @param parameterSchema the value, {@code null} for absent
     * @return this builder
     */
    public Builder parameterSchema(@Nullable JsonObject parameterSchema) {
      this.parameterSchema = parameterSchema;
      return this;
    }

    /**
     * Sets {@code interpretation}.
     *
     * @param interpretation the value, {@code null} for absent
     * @return this builder
     */
    public Builder interpretation(@Nullable String interpretation) {
      this.interpretation = interpretation;
      return this;
    }

    /**
     * Sets {@code indeterminateCases}.
     *
     * @param indeterminateCases the value, {@code null} for absent
     * @return this builder
     */
    public Builder indeterminateCases(@Nullable List<String> indeterminateCases) {
      this.indeterminateCases = indeterminateCases;
      return this;
    }

    /**
     * Sets {@code valueType} (optional).
     *
     * @param valueType the value, {@code null} for absent
     * @return this builder
     */
    public Builder valueType(@Nullable ValueType valueType) {
      this.valueType = valueType;
      return this;
    }

    /**
     * Sets {@code unit} (optional).
     *
     * @param unit the value, {@code null} for absent
     * @return this builder
     */
    public Builder unit(@Nullable String unit) {
      this.unit = unit;
      return this;
    }

    /**
     * Sets {@code range} (optional).
     *
     * @param range the value, {@code null} for absent
     * @return this builder
     */
    public Builder range(@Nullable ValueRange range) {
      this.range = range;
      return this;
    }

    /**
     * Sets {@code requiredDetails} (optional).
     *
     * @param requiredDetails the value, {@code null} for absent
     * @return this builder
     */
    public Builder requiredDetails(@Nullable Map<String, String> requiredDetails) {
      this.requiredDetails = requiredDetails;
      return this;
    }

    /**
     * Sets {@code dependencies} (optional).
     *
     * @param dependencies the value, {@code null} for absent
     * @return this builder
     */
    public Builder dependencies(@Nullable List<ArtifactRef> dependencies) {
      this.dependencies = dependencies;
      return this;
    }

    /**
     * Sets {@code dimension} (optional).
     *
     * @param dimension the value, {@code null} for absent
     * @return this builder
     */
    public Builder dimension(@Nullable String dimension) {
      this.dimension = dimension;
      return this;
    }

    /**
     * Runs the checks of reading on the equivalent JSON.
     *
     * @return the model object or the violations
     */
    public Validation<AssertionDefinition> build() {
      return read(
          ArtifactWriter.assertionDefinition(
              id,
              version,
              kind,
              name,
              assessedProperty,
              parameterSchema,
              interpretation,
              indeterminateCases,
              valueType,
              unit,
              range,
              requiredDetails,
              dependencies,
              dimension));
    }
  }
}
