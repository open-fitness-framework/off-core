package org.openfitnessframework.off.core.value;

import java.util.Optional;

/**
 * A comparison operator for typed values (OFF 0.3 §4.2).
 *
 * @see ValueType#allows(ComparisonOperator)
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.2</a>
 */
public enum ComparisonOperator {
  /** {@code eq}: equal. */
  EQ("eq"),
  /** {@code ne}: not equal. */
  NE("ne"),
  /** {@code lt}: less than. */
  LT("lt"),
  /** {@code lte}: less than or equal. */
  LTE("lte"),
  /** {@code gt}: greater than. */
  GT("gt"),
  /** {@code gte}: greater than or equal. */
  GTE("gte");

  private final String specName;

  ComparisonOperator(String specName) {
    this.specName = specName;
  }

  /**
   * Returns the name used in OFF documents.
   *
   * @return the specification name, e.g. {@code lte}
   */
  public String specName() {
    return specName;
  }

  /**
   * Finds an operator by its specification name (case-sensitive).
   *
   * @param name the name, e.g. {@code lte}
   * @return the operator, or empty for an unknown name
   */
  public static Optional<ComparisonOperator> fromSpecName(String name) {
    for (ComparisonOperator operator : values()) {
      if (operator.specName.equals(name)) {
        return Optional.of(operator);
      }
    }
    return Optional.empty();
  }

  /** Applies the operator to the result of a {@code compareTo}. */
  boolean test(int comparison) {
    return switch (this) {
      case EQ -> comparison == 0;
      case NE -> comparison != 0;
      case LT -> comparison < 0;
      case LTE -> comparison <= 0;
      case GT -> comparison > 0;
      case GTE -> comparison >= 0;
    };
  }
}
