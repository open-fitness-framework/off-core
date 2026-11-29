package org.openfitnessframework.off.core.eval;

import java.util.List;
import java.util.Objects;
import org.openfitnessframework.off.core.model.DecisionError;

/**
 * The evaluation cannot be performed (OFF 0.3 §10.1): the decision has {@code evaluationStatus}
 * "error", result {@code null} and exactly these {@code errors}.
 *
 * <p>Codes: {@code INVALID_REQUEST}, {@code INVALID_PROFILE}, {@code POLICY_UNAVAILABLE}, {@code
 * UNSUPPORTED_EXTENSION}, {@code RESOURCE_LIMIT}. Each message names the document, the fine-grained
 * off-core code and the JSON Pointer of the problem. The order is request, policy, profile,
 * cross-checks.
 *
 * @param errors the errors, at least one
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1, §11</a>
 */
public record EvaluationError(List<DecisionError> errors) implements PreparationResult {

  /**
   * Creates the result.
   *
   * @throws IllegalArgumentException if the list is empty
   */
  public EvaluationError {
    errors = List.copyOf(Objects.requireNonNull(errors, "errors"));
    if (errors.isEmpty()) {
      throw new IllegalArgumentException("an evaluation error needs at least one error");
    }
  }
}
