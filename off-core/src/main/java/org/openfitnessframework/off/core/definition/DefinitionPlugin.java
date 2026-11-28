package org.openfitnessframework.off.core.definition;

import java.util.List;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Requirement;

/**
 * SPI for domain checks of one assertion definition (OFF 0.3 §7.1, §7.3).
 *
 * <p>A plug-in is passed in explicitly with a {@link DefinitionEntry}; off-core never discovers
 * plug-ins. It runs only after the generic checks of a record or requirement found no problem, and
 * it can only report problems: it cannot set or change an outcome, a condition result or a
 * decision.
 *
 * <p>Allowed problems:
 *
 * <ul>
 *   <li>record problems: code {@code INVALID_VALUE}, {@code UNIT_MISMATCH} or {@code INCONCLUSIVE},
 *       pointer {@code ""} or an existing value of the record's JSON form (e.g. {@code /value},
 *       {@code /details/eligibleRecords});
 *   <li>requirement problems: code {@code INVALID_VALUE} or {@code UNIT_MISMATCH}, pointer {@code
 *       ""} or an existing value of the requirement's JSON form (e.g. {@code /condition/expected}).
 * </ul>
 *
 * <p>If a method throws (including {@code StackOverflowError}, but not other {@code
 * VirtualMachineError}s), returns {@code null}, or returns a problem with another code or a pointer
 * outside its object, off-core replaces its result with one {@code PLUGIN_FAILURE}: the record is
 * excluded ({@code EXECUTION_ERROR}), or the profile is invalid ({@code INVALID_PROFILE}).
 *
 * <p>Implementations should be stateless and must be safe to call from several threads.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1, §7.3</a>
 */
public interface DefinitionPlugin {

  /**
   * Returns the one definition this plug-in checks; it must equal the {@code ArtifactRef} of its
   * entry exactly.
   *
   * @return the definition reference
   */
  ArtifactRef definition();

  /**
   * Checks a record that passed the generic checks.
   *
   * @param record the record
   * @param definition its definition
   * @param context read-only data of the report the record belongs to
   * @return the problems, with pointers relative to the record; empty if the record is consistent
   */
  List<Violation> checkRecord(
      AssertionRecord record, AssertionDefinition definition, ReportContext context);

  /**
   * Checks a requirement that passed the generic checks. The default finds no problem.
   *
   * @param requirement the requirement
   * @param definition its definition
   * @return the problems, with pointers relative to the requirement; empty if it is consistent
   */
  default List<Violation> checkRequirement(
      Requirement requirement, AssertionDefinition definition) {
    return List.of();
  }
}
