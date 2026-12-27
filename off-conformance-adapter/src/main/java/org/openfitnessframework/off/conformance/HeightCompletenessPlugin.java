package org.openfitnessframework.off.conformance;

import java.math.BigDecimal;
import java.math.BigInteger;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.definition.DefinitionPlugin;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonString;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Digest;
import org.openfitnessframework.off.core.model.ExecutionStatus;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * The plug-in for the §7.3 example definition, attribute completeness of Appendix A (AC-18): a
 * completed measurement's {@code value} must equal {@code presentRecords / eligibleRecords}
 * truncated downward to 12 decimal places.
 *
 * <ul>
 *   <li>a different value → {@code INVALID_VALUE} at {@code /value};
 *   <li>a count that is not an integer string → {@code INVALID_VALUE} at {@code /details/<name>};
 *   <li>{@code eligibleRecords} {@code "0"} → {@code INCONCLUSIVE} at {@code /value}.
 * </ul>
 *
 * Same behaviour as the PROJ-7 test plug-in (PROJ-7 AC-27). Stateless and thread-safe.
 */
final class HeightCompletenessPlugin implements DefinitionPlugin {

  /** The exact reference of the §7.3 example definition (Appendix A). */
  static final ArtifactRef REF =
      new ArtifactRef(
          "https://defs.example.org/off/attribute-completeness/1.0",
          new Digest(
              Digest.SHA_256, "9e2efca934af8ac63cd33de17381b3641b0ef24031fb6eeb06e216d3099e282d"));

  private static final Pattern COUNT = Pattern.compile("0|[1-9][0-9]*");

  @Override
  public ArtifactRef definition() {
    return REF;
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
              "value " + value.value() + " differs from " + expected.toPlainString() + " (§7.3)"));
    }
    return List.of();
  }

  private static @Nullable BigInteger count(
      JsonObject details, String name, List<Violation> problems) {
    JsonValue member = details.members().get(name);
    if (member instanceof JsonString s && COUNT.matcher(s.value()).matches()) {
      return new BigInteger(s.value());
    }
    problems.add(
        new Violation(
            ViolationCode.INVALID_VALUE,
            "/details/" + name,
            name + " is missing or not an integer string"));
    return null;
  }
}
