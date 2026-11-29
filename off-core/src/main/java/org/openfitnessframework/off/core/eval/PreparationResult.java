package org.openfitnessframework.off.core.eval;

/**
 * The result of {@link EvaluationPreparation#prepare}: exactly one of {@link EvaluationError} or
 * {@link PreparedEvaluation}.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1,
 *     §10.2</a>
 */
public sealed interface PreparationResult permits EvaluationError, PreparedEvaluation {

  /**
   * Tells whether the evaluation can continue.
   *
   * @return {@code true} only for a {@link PreparedEvaluation}
   */
  default boolean isPrepared() {
    return this instanceof PreparedEvaluation;
  }
}
