package org.openfitnessframework.off.core.value;

import java.util.Optional;
import java.util.Set;

/**
 * The type of a typed value (OFF 0.3 §4.2).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.2</a>
 */
public enum ValueType {
  /** {@code boolean}: JSON {@code true} or {@code false}. */
  BOOLEAN("boolean"),
  /** {@code decimal}: exact decimal string with a unit. */
  DECIMAL("decimal"),
  /** {@code integer}: integer string of any size with a unit. */
  INTEGER("integer"),
  /** {@code string}: any JSON string. */
  STRING("string"),
  /** {@code iri}: an absolute URI. */
  IRI("iri");

  private static final Set<ComparisonOperator> EQUALITY =
      Set.of(ComparisonOperator.EQ, ComparisonOperator.NE);

  private final String specName;

  ValueType(String specName) {
    this.specName = specName;
  }

  /**
   * Returns the name used in the {@code type} member.
   *
   * @return the specification name, e.g. {@code decimal}
   */
  public String specName() {
    return specName;
  }

  /**
   * Tells whether values of this type carry a {@code unit} ({@code decimal} and {@code integer}).
   *
   * @return {@code true} for the numeric types
   */
  public boolean isNumeric() {
    return this == DECIMAL || this == INTEGER;
  }

  /**
   * Tells whether an operator is allowed for this type: {@code eq} and {@code ne} for all types,
   * {@code lt}, {@code lte}, {@code gt} and {@code gte} only for {@code decimal} and {@code
   * integer}.
   *
   * @param operator the operator
   * @return {@code true} if allowed
   */
  public boolean allows(ComparisonOperator operator) {
    return isNumeric() || EQUALITY.contains(operator);
  }

  /**
   * Finds a type by its specification name (case-sensitive).
   *
   * @param name the name, e.g. {@code decimal}
   * @return the type, or empty for an unknown name
   */
  public static Optional<ValueType> fromSpecName(String name) {
    for (ValueType type : values()) {
      if (type.specName.equals(name)) {
        return Optional.of(type);
      }
    }
    return Optional.empty();
  }
}
