package org.openfitnessframework.off.core.model;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonConvertible;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.internal.ReportReader;
import org.openfitnessframework.off.core.model.internal.ReportWriter;

/**
 * A tool of an assessment (OFF 0.3 §6.2): exactly {@code id} (absolute URI) and {@code version}
 * (non-empty string).
 *
 * <p>Violation codes of {@link #read} and {@link #of}: {@code WRONG_JSON_TYPE}, {@code
 * MISSING_MEMBER}, {@code UNKNOWN_MEMBER}, {@code INVALID_URI}, {@code INVALID_VALUE} (empty
 * version).
 *
 * @param id the tool identifier, an absolute URI
 * @param version the tool version, not empty
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.2</a>
 */
public record Tool(String id, String version) implements JsonConvertible {

  /**
   * Creates a tool; prefer {@link #of}, which returns violations instead.
   *
   * @throws IllegalArgumentException if the tool breaks a rule of §6.2
   */
  public Tool {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(version, "version");
    ReportReader.require(ReportWriter.tool(id, version), ReportReader::readTool, "Tool");
  }

  /**
   * Builds a tool with the checks of reading.
   *
   * @param id the identifier ({@code null} = absent)
   * @param version the version ({@code null} = absent)
   * @return the tool or the violations
   */
  public static Validation<Tool> of(@Nullable String id, @Nullable String version) {
    return read(ReportWriter.tool(id, version));
  }

  /**
   * Reads a tool entry; pointers are relative to it.
   *
   * @param json the JSON value
   * @return the tool or all violations
   */
  public static Validation<Tool> read(JsonValue json) {
    return ReportReader.read(json, ReportReader::readTool);
  }

  /**
   * Converts this tool to a JSON tree.
   *
   * @return the JSON object
   */
  @Override
  public JsonObject toJson() {
    return ReportWriter.tool(id, version);
  }
}
