package org.openfitnessframework.off.core.trust;

import java.util.Objects;

/**
 * One reason why effective evidence constraints can never be met (OFF 0.3 §5.3, §8.2): an empty
 * intersection of profile and policy.
 *
 * @param member the constraint member whose intersection is empty: {@code allowedIssuers}, {@code
 *     allowedMethods} or {@code allowedCoverage}
 * @param message English text for {@code limitations}, e.g. "allowedMethods of profile and policy
 *     have no common entry"
 * @see EffectiveConstraints
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3</a>
 */
public record UnsatisfiableCause(String member, String message) {

  /** Creates a cause. */
  public UnsatisfiableCause {
    Objects.requireNonNull(member, "member");
    Objects.requireNonNull(message, "message");
  }
}
