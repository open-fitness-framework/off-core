package org.openfitnessframework.off.core.definition;

import java.util.List;
import java.util.Objects;
import org.openfitnessframework.off.core.model.Assessment;
import org.openfitnessframework.off.core.model.AssetBinding;
import org.openfitnessframework.off.core.model.EvidenceItem;
import org.openfitnessframework.off.core.model.FitnessReport;

/**
 * Read-only data of the report a record belongs to, for {@link DefinitionPlugin#checkRecord} (OFF
 * 0.3 §6.2, §6.4).
 *
 * @param subject the report's {@code subject}
 * @param assessment the report's {@code assessment}
 * @param evidence the report's evidence items
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.2</a>
 */
public record ReportContext(
    AssetBinding subject, Assessment assessment, List<EvidenceItem> evidence) {

  /** Creates the context; the evidence list is copied. */
  public ReportContext {
    Objects.requireNonNull(subject, "subject");
    Objects.requireNonNull(assessment, "assessment");
    evidence = List.copyOf(Objects.requireNonNull(evidence, "evidence"));
  }

  /**
   * Takes the context from a report.
   *
   * @param report the report
   * @return its subject, assessment and evidence items
   */
  public static ReportContext of(FitnessReport report) {
    return new ReportContext(report.subject(), report.assessment(), report.evidence());
  }
}
