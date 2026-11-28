package org.openfitnessframework.off.core.trust;

import java.util.List;
import java.util.Objects;

/**
 * The result of a definition authorization or an admission check (OFF 0.3 §5.3, §8.2): passed, or
 * every failed reason in the fixed order issuer, definition, method, coverage, time.
 *
 * @param reasons the failed reasons; empty means authorized or admitted
 * @see TrustPolicies
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3, §8.2</a>
 */
public record TrustCheck(List<TrustReason> reasons) {

  private static final TrustCheck PASSED = new TrustCheck(List.of());

  /** Creates a result. */
  public TrustCheck {
    reasons = List.copyOf(Objects.requireNonNull(reasons, "reasons"));
  }

  /**
   * Returns the passed result.
   *
   * @return a result without reasons
   */
  public static TrustCheck passed() {
    return PASSED;
  }

  /**
   * Tells whether the check passed (authorized or admitted).
   *
   * @return {@code true} if there are no reasons
   */
  public boolean isPassed() {
    return reasons.isEmpty();
  }

  /**
   * Returns the reason codes in order.
   *
   * @return the codes of {@link #reasons()}
   */
  public List<TrustReasonCode> codes() {
    return reasons.stream().map(TrustReason::code).toList();
  }
}
