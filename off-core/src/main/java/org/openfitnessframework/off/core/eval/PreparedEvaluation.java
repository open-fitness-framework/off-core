package org.openfitnessframework.off.core.eval;

import java.util.List;
import java.util.Objects;
import org.openfitnessframework.off.core.definition.CheckedProfile;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.TrustPolicy;

/**
 * Validated inputs and the complete report inventory after steps 1–5 (OFF 0.3 §10.1, §10.2).
 *
 * @param request the validated request
 * @param checkedProfile the validated profile with the requirements whose definition is not
 *     supported (PROJ-7)
 * @param policy the validated, authorized trust policy
 * @param inventory one entry per {@code reportResources} entry, in the request's order
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1,
 *     §10.2</a>
 */
public record PreparedEvaluation(
    EvaluationRequest request,
    CheckedProfile checkedProfile,
    TrustPolicy policy,
    List<InventoryEntry> inventory)
    implements PreparationResult {

  /** Creates the result; the inventory is copied. */
  public PreparedEvaluation {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(checkedProfile, "checkedProfile");
    Objects.requireNonNull(policy, "policy");
    inventory = List.copyOf(Objects.requireNonNull(inventory, "inventory"));
  }

  /**
   * Returns the validated profile.
   *
   * @return the profile of {@link #checkedProfile()}
   */
  public FitnessProfile profile() {
    return checkedProfile.profile();
  }
}
