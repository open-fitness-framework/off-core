package org.openfitnessframework.off.core.produce;

import java.util.Objects;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.resolve.InMemoryResolver;

/**
 * An evaluation request assembled by {@link RequestAssembler} (OFF 0.3 §9), ready to evaluate.
 *
 * <p>The resolver holds exactly the given profile, trust policy and report bytes under their
 * retrieval {@code id}s, plus the request's own JCS bytes under the request {@code id}, so {@code
 * Evaluator.evaluate(ref(), …)} can run directly. Immutable and thread-safe.
 *
 * @param request the request
 * @param ref the reference to the request's JCS bytes (request {@code id}, SHA-256)
 * @param resolver the in-memory resolver with profile, policy, reports and the request
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §9</a>
 */
public record AssembledRequest(
    EvaluationRequest request, ArtifactRef ref, InMemoryResolver resolver) {

  /** Creates the value. */
  public AssembledRequest {
    Objects.requireNonNull(request, "request");
    Objects.requireNonNull(ref, "ref");
    Objects.requireNonNull(resolver, "resolver");
  }
}
