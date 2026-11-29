package org.openfitnessframework.off.core.eval;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.ViolationCode;
import org.openfitnessframework.off.core.definition.CheckedProfile;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.resolve.Resolution;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;

/**
 * Step 1 of the evaluation (§10.1): the request, the authorized policy, the profile and the
 * cross-checks between them. Collects all errors in the order request, policy, profile,
 * cross-checks.
 */
final class InputStep {

  static final String INVALID_REQUEST = "INVALID_REQUEST";
  static final String INVALID_PROFILE = "INVALID_PROFILE";
  static final String POLICY_UNAVAILABLE = "POLICY_UNAVAILABLE";
  static final String UNSUPPORTED_EXTENSION = "UNSUPPORTED_EXTENSION";
  static final String RESOURCE_LIMIT = "RESOURCE_LIMIT";

  /** The validated inputs. */
  record Inputs(CheckedProfile profile, TrustPolicy policy) {}

  private final EvaluationRequest request;
  private final Set<ArtifactRef> authorizedPolicies;
  private final SupportedDefinitions definitions;
  private final EvaluationLimits limits;
  private final VerifiedResolution resolution;
  private final ByteBudget budget;
  private final List<DecisionError> errors = new ArrayList<>();

  InputStep(
      EvaluationRequest request,
      Set<ArtifactRef> authorizedPolicies,
      SupportedDefinitions definitions,
      EvaluationLimits limits,
      VerifiedResolution resolution,
      ByteBudget budget) {
    this.request = request;
    this.authorizedPolicies = authorizedPolicies;
    this.definitions = definitions;
    this.limits = limits;
    this.resolution = resolution;
    this.budget = budget;
  }

  /** Maps the violations of reading request bytes to errors (AC-3, AC-4). */
  static List<DecisionError> requestErrors(List<Violation> violations) {
    List<DecisionError> errors = new ArrayList<>();
    for (Violation v : violations) {
      errors.add(error(code(v, INVALID_REQUEST, RESOURCE_LIMIT), "request", v));
    }
    return errors;
  }

  /**
   * Runs the step.
   *
   * @return the validated inputs, or {@code null} if {@link #errors()} is not empty or the byte
   *     budget is exceeded
   */
  @Nullable Inputs run() {
    TrustPolicy policy = policy();
    CheckedProfile profile = profile();
    if (budget.isExceeded()) {
      return null;
    }
    if (policy != null && profile != null) {
      crossChecks(profile.profile(), policy);
    }
    return errors.isEmpty() && policy != null && profile != null
        ? new Inputs(profile, policy)
        : null;
  }

  List<DecisionError> errors() {
    return List.copyOf(errors);
  }

  private @Nullable TrustPolicy policy() {
    ArtifactRef ref = request.trustPolicy();
    String document = "trust policy " + ref.id();
    if (!authorizedPolicies.contains(ref)) {
      errors.add(
          new DecisionError(
              POLICY_UNAVAILABLE,
              document
                  + ": trustPolicy at \"/trustPolicy\" of the request (sha-256 "
                  + ref.digest().value()
                  + ") is not one of the policies authorized by the application"));
      return null;
    }
    byte[] bytes = resolve(ref, document, POLICY_UNAVAILABLE, POLICY_UNAVAILABLE);
    if (bytes == null) {
      return null;
    }
    Validation<TrustPolicy> policy = TrustPolicy.read(bytes, limits.documentLimits());
    for (Violation v : policy.violations()) {
      errors.add(error(code(v, POLICY_UNAVAILABLE, POLICY_UNAVAILABLE), document, v));
    }
    return policy.isValid() ? policy.value() : null;
  }

  private @Nullable CheckedProfile profile() {
    ArtifactRef ref = request.profile();
    String document = "profile " + ref.id();
    byte[] bytes = resolve(ref, document, INVALID_PROFILE, RESOURCE_LIMIT);
    if (bytes == null) {
      return null;
    }
    Validation<FitnessProfile> profile = FitnessProfile.read(bytes, limits.documentLimits());
    for (Violation v : profile.violations()) {
      errors.add(error(code(v, INVALID_PROFILE, RESOURCE_LIMIT), document, v));
    }
    if (!profile.isValid()) {
      return null;
    }
    // PROJ-7: a requirement that contradicts its supported definition makes the profile invalid
    Validation<CheckedProfile> checked = definitions.checkRequirements(profile.value());
    for (Violation v : checked.violations()) {
      errors.add(error(INVALID_PROFILE, document, v));
    }
    return checked.isValid() ? checked.value() : null;
  }

  /**
   * Resolves a profile or policy; not found and digest mismatch give {@code unavailableCode}, the
   * artifact limit gives {@code limitCode}. Counts verified bytes against the budget.
   */
  private byte @Nullable [] resolve(
      ArtifactRef ref, String document, String unavailableCode, String limitCode) {
    Resolution resolved = resolution.resolve(ref);
    switch (resolved) {
      case Resolution.Verified verified -> {
        budget.add(verified.length());
        return verified.bytes();
      }
      case Resolution.NotFound notFound ->
          errors.add(
              new DecisionError(
                  unavailableCode, document + ": NOT_FOUND at \"\": " + notFound.message()));
      case Resolution.DigestMismatch mismatch ->
          errors.add(
              new DecisionError(
                  unavailableCode,
                  document + ": " + mismatch.code() + " at \"\": " + mismatch.message()));
      case Resolution.ResourceLimit limit ->
          errors.add(
              new DecisionError(
                  limitCode, document + ": " + limit.code() + " at \"\": " + limit.message()));
    }
    return null;
  }

  private void crossChecks(FitnessProfile profile, TrustPolicy policy) {
    if (!request.purpose().equals(profile.purpose().id())) {
      errors.add(
          new DecisionError(
              INVALID_REQUEST,
              "request: purpose at \"/purpose\": \""
                  + request.purpose()
                  + "\" differs from the profile's purpose.id \""
                  + profile.purpose().id()
                  + "\""));
    }
    if (!extensionsConsistent(
        request.requiredExtensions(), profile.requiredExtensions(), policy.requiredExtensions())) {
      errors.add(
          new DecisionError(
              INVALID_REQUEST,
              "request: requiredExtensions at \"/requiredExtensions\": "
                  + set(request.requiredExtensions())
                  + " differ from the union of the profile's and the policy's "
                  + union(profile.requiredExtensions(), policy.requiredExtensions())));
    }
  }

  /**
   * §9: the request's {@code requiredExtensions} (absent = none) equal the union of the profile's
   * and the policy's, compared as sets. With off-core's validation all three are always absent; the
   * check stays so that the rule holds once an extension is supported.
   */
  static boolean extensionsConsistent(
      @Nullable List<String> request,
      @Nullable List<String> profile,
      @Nullable List<String> policy) {
    return set(request).equals(union(profile, policy));
  }

  private static Set<String> union(@Nullable List<String> a, @Nullable List<String> b) {
    Set<String> union = set(a);
    union.addAll(set(b));
    return union;
  }

  private static Set<String> set(@Nullable List<String> values) {
    return values == null ? new TreeSet<>() : new TreeSet<>(values);
  }

  /** The error code of a reading violation of a document. */
  private static String code(Violation v, String invalidCode, String limitCode) {
    if (v.code() == ViolationCode.UNSUPPORTED_EXTENSION) {
      return UNSUPPORTED_EXTENSION;
    }
    if (v.code() == ViolationCode.RESOURCE_LIMIT) {
      return limitCode;
    }
    return invalidCode;
  }

  /** An error naming the document, the fine-grained code and the pointer (AC-10). */
  static DecisionError error(String code, String document, Violation v) {
    return new DecisionError(
        code, document + ": " + v.code() + " at \"" + v.pointer() + "\": " + v.message());
  }
}
