package org.openfitnessframework.off.core.definition;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * Test plug-in for the §7.3 example definition (height completeness): the value must equal {@code
 * presentRecords / eligibleRecords} truncated downward to 12 decimal places.
 *
 * <p>Public so that the end-to-end tests of the specification examples (PROJ-12) can use it.
 */
public final class HeightCompletenessPlugin implements DefinitionPlugin {

  private static final Pattern COUNT = Pattern.compile("0|[1-9][0-9]*");

  private final ArtifactRef definition;

  /**
   * Creates the plug-in for a definition.
   *
   * @param definition the exact reference of the height-completeness definition
   */
  public HeightCompletenessPlugin(ArtifactRef definition) {
    this.definition = definition;
  }

  @Override
  public ArtifactRef definition() {
    return definition;
  }

  @Override
  public List<Violation> checkRecord(
      AssertionRecord record, AssertionDefinition definition, ReportContext context) {
    TypedValue value = record.value();
    JsonObject details = record.details();
    if (record.executionStatus() != ExecutionStatus.COMPLETED || value == null || details == null) {
      return List.of();
    }
    List<Violation> problems = new ArrayList<>();
    BigInteger present = count(details, "presentRecords", problems);
    BigInteger eligible = count(details, "eligibleRecords", problems);
    if (present == null || eligible == null) {
      return List.copyOf(problems);
    }
    if (eligible.signum() == 0) {
      return List.of(
          new Violation(ViolationCode.INCONCLUSIVE, "/value", "no eligible records (§7.3)"));
    }
    BigDecimal expected =
        new BigDecimal(present).divide(new BigDecimal(eligible), 12, RoundingMode.DOWN);
    if (value.decimalValue().compareTo(expected) != 0) {
      return List.of(
          new Violation(
              ViolationCode.INVALID_VALUE,
              "/value",
              "value " + value.value() + " differs from " + expected.toPlainString()));
    }
    return List.of();
  }

  private static @Nullable BigInteger count(
      JsonObject details, String name, List<Violation> problems) {
    JsonValue member = Objects.requireNonNull(details.members().get(name), name);
    if (member instanceof JsonString s && COUNT.matcher(s.value()).matches()) {
      return new BigInteger(s.value());
    }
    problems.add(
        new Violation(
            ViolationCode.INVALID_VALUE, "/details/" + name, name + " is not an integer string"));
    return null;
  }
}
