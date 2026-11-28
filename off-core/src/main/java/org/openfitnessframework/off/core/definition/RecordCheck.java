package org.openfitnessframework.off.core.definition;

import java.util.List;
import java.util.Objects;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * The result of checking a record against its definition (OFF 0.3 §6.3, §7.1).
 *
 * <p>{@link Unsupported}: the definition is not in the set (the evaluation reports {@code
 * UNSUPPORTED_DEFINITION}). {@link Consistent}: no problem. {@link Excluded}: the record is
 * excluded with the problems; each problem's code maps to a spec reason code with {@link
 * DefinitionReasonCodes#forRecord}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.3, §7.1</a>
 */
public sealed interface RecordCheck {

  /**
   * Returns the problems.
   *
   * @return the problems, empty unless {@link Excluded}
   */
  List<Violation> problems();

  /**
   * The record's definition is not supported; no check ran.
   *
   * @param definition the unsupported reference
   */
  record Unsupported(ArtifactRef definition) implements RecordCheck {

    /** Creates the result. */
    public Unsupported {
      Objects.requireNonNull(definition, "definition");
    }

    @Override
    public List<Violation> problems() {
      return List.of();
    }
  }

  /** The record passed all checks. */
  record Consistent() implements RecordCheck {

    @Override
    public List<Violation> problems() {
      return List.of();
    }
  }

  /**
   * The record contradicts its definition and is excluded.
   *
   * @param problems all problems, at least one, ordered by pointer, then code; pointers are
   *     relative to the record
   */
  record Excluded(List<Violation> problems) implements RecordCheck {

    /**
     * Creates the result.
     *
     * @throws IllegalArgumentException if there is no problem
     */
    public Excluded {
      problems = List.copyOf(problems);
      if (problems.isEmpty()) {
        throw new IllegalArgumentException("an excluded record needs at least one problem");
      }
    }
  }
}
