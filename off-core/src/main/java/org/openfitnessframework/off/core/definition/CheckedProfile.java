package org.openfitnessframework.off.core.definition;

import java.util.List;
import java.util.Objects;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.Requirement;

/**
 * A profile whose requirements passed the checks against their supported definitions (OFF 0.3 §5.2,
 * §7.1).
 *
 * @param profile the profile
 * @param unsupported the requirements whose definition is not supported, in document order; they
 *     are not a violation (the evaluation reports {@code UNSUPPORTED_DEFINITION} for them)
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.2</a>
 */
public record CheckedProfile(FitnessProfile profile, List<Requirement> unsupported) {

  /** Creates the result; the list is copied. */
  public CheckedProfile {
    Objects.requireNonNull(profile, "profile");
    unsupported = List.copyOf(Objects.requireNonNull(unsupported, "unsupported"));
  }
}
