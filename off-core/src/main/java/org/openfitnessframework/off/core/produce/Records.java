package org.openfitnessframework.off.core.produce;

import java.util.Objects;
import org.openfitnessframework.off.core.model.RecordKind;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * Starts assertion records from profile requirements (OFF 0.3 §5.2, §6.3).
 *
 * <p>A record started from a requirement carries exactly the requirement's {@code
 * statement.definition} and {@code statement.parameters}, so it matches the requirement in the
 * evaluation (§10.3) and is never excluded for {@code PARAMETERS_MISMATCH} because of a copying
 * mistake. Stateless and thread-safe.
 *
 * @see RecordDraft
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2, §6.3</a>
 */
public final class Records {

  private Records() {}

  /**
   * Starts a record from a requirement; the kind follows the requirement's condition: {@code test}
   * for an expected {@code boolean} value, otherwise {@code measurement}.
   *
   * @param requirement the requirement whose statement is copied
   * @param id the local record identifier (checked when the record is built)
   * @return the draft, without result or status yet
   */
  public static RecordDraft start(Requirement requirement, String id) {
    Objects.requireNonNull(requirement, "requirement");
    return start(requirement, id, kindOf(requirement));
  }

  /**
   * Starts a record from a requirement with an explicit kind, e.g. a {@code measurement} of a
   * definition with {@code valueType} {@code boolean}.
   *
   * @param requirement the requirement whose statement is copied
   * @param id the local record identifier (checked when the record is built)
   * @param kind the record kind
   * @return the draft, without result or status yet
   */
  public static RecordDraft start(Requirement requirement, String id, RecordKind kind) {
    Objects.requireNonNull(requirement, "requirement");
    return RecordDraft.of(
        Objects.requireNonNull(id, "id"),
        Objects.requireNonNull(kind, "kind"),
        requirement.statement().definition(),
        requirement.statement().parameters());
  }

  /**
   * The default kind for a requirement: {@code test} for an expected {@code boolean} value,
   * otherwise {@code measurement}.
   *
   * @param requirement the requirement
   * @return the kind
   */
  public static RecordKind kindOf(Requirement requirement) {
    return requirement.condition().expected().type() == ValueType.BOOLEAN
        ? RecordKind.TEST
        : RecordKind.MEASUREMENT;
  }
}
