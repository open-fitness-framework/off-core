package org.openfitnessframework.off.core.eval;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;

/**
 * The result of {@link Evaluator#evaluateWithInventory}: the decision and, for a completed
 * decision, the report inventory of the same run.
 *
 * <p>For an error decision ({@code evaluationStatus} {@code error}) there is no inventory: {@link
 * #inventory()} is empty. A completed decision of a request with an empty {@code reportResources}
 * has an inventory that is an empty list.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10, §11</a>
 */
public final class EvaluationResult {

  private final FitnessDecision decision;
  private final @Nullable List<InventoryEntry> inventory;

  private EvaluationResult(FitnessDecision decision, @Nullable List<InventoryEntry> inventory) {
    this.decision = decision;
    this.inventory = inventory;
  }

  /**
   * Creates the result of a completed decision.
   *
   * @param decision the completed decision
   * @param inventory one entry per {@code reportResources} entry, in the request's order; copied
   * @return the result
   * @throws IllegalArgumentException if the decision is not completed
   */
  public static EvaluationResult completed(
      FitnessDecision decision, List<InventoryEntry> inventory) {
    Objects.requireNonNull(decision, "decision");
    if (decision.evaluationStatus() != EvaluationStatus.COMPLETED) {
      throw new IllegalArgumentException("an inventory belongs to a completed decision only");
    }
    return new EvaluationResult(
        decision, List.copyOf(Objects.requireNonNull(inventory, "inventory")));
  }

  /**
   * Creates the result of an error decision, without inventory.
   *
   * @param decision the error decision
   * @return the result
   * @throws IllegalArgumentException if the decision is not an error decision
   */
  public static EvaluationResult error(FitnessDecision decision) {
    Objects.requireNonNull(decision, "decision");
    if (decision.evaluationStatus() != EvaluationStatus.ERROR) {
      throw new IllegalArgumentException("a completed decision needs its inventory");
    }
    return new EvaluationResult(decision, null);
  }

  /**
   * Returns the decision.
   *
   * @return the decision, JCS-identical to {@link Evaluator#evaluate} with the same arguments
   */
  public FitnessDecision decision() {
    return decision;
  }

  /**
   * Returns the report inventory of a completed decision.
   *
   * @return the inventory, equal to that of {@link EvaluationPreparation#prepare} for the same
   *     request; empty for an error decision
   */
  public Optional<List<InventoryEntry>> inventory() {
    return Optional.ofNullable(inventory);
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof EvaluationResult r
        && decision.equals(r.decision)
        && Objects.equals(inventory, r.inventory);
  }

  @Override
  public int hashCode() {
    return 31 * decision.hashCode() + Objects.hashCode(inventory);
  }

  @Override
  public String toString() {
    return "EvaluationResult[decision="
        + decision.id()
        + ", status="
        + decision.evaluationStatus()
        + ", inventory="
        + (inventory == null ? "none" : inventory.size() + " entries")
        + "]";
  }
}
