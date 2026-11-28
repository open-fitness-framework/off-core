package org.openfitnessframework.off.core.trust;

import java.util.List;
import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.EvidenceAccess;

/**
 * The evidence constraints of one requirement combined with the local trust policy (OFF 0.3 §5.3,
 * §8.2). Profile constraints only narrow the policy, never widen it.
 *
 * <p>Created by {@link TrustPolicies#effectiveConstraints}. Sets are deduplicated and sorted in
 * plain string order (issuers by string; methods by {@code id}, then digest algorithm, then digest
 * value; coverage by its specification name), so the result does not depend on the order of the
 * input arrays. An empty intersection stays empty and adds an {@link UnsatisfiableCause}. Instances
 * are immutable and thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3, §8.2</a>
 */
public final class EffectiveConstraints {

  private final List<String> issuers;
  private final @Nullable List<ArtifactRef> methods;
  private final List<CoverageKind> coverage;
  private final @Nullable Long maxAssessmentAgeSeconds;
  private final EvidenceAccess evidenceAccess;
  private final List<UnsatisfiableCause> unsatisfiableCauses;
  private final List<String> policyIssuers;

  EffectiveConstraints(
      List<String> issuers,
      @Nullable List<ArtifactRef> methods,
      List<CoverageKind> coverage,
      @Nullable Long maxAssessmentAgeSeconds,
      EvidenceAccess evidenceAccess,
      List<UnsatisfiableCause> unsatisfiableCauses,
      List<String> policyIssuers) {
    this.issuers = List.copyOf(issuers);
    this.methods = methods == null ? null : List.copyOf(methods);
    this.coverage = List.copyOf(coverage);
    this.maxAssessmentAgeSeconds = maxAssessmentAgeSeconds;
    this.evidenceAccess = Objects.requireNonNull(evidenceAccess, "evidenceAccess");
    this.unsatisfiableCauses = List.copyOf(unsatisfiableCauses);
    this.policyIssuers = List.copyOf(policyIssuers);
  }

  /**
   * Returns the effective issuers: the policy's trusted issuers, narrowed by the requirement's
   * {@code allowedIssuers}.
   *
   * @return the sorted issuers, possibly empty
   */
  public List<String> issuers() {
    return issuers;
  }

  /**
   * Returns the effective methods.
   *
   * @return the sorted methods, possibly empty; empty {@link Optional} for "any method"
   */
  public Optional<List<ArtifactRef>> methods() {
    return Optional.ofNullable(methods);
  }

  /**
   * Tells whether any method is allowed (neither profile nor policy restricts methods).
   *
   * @return {@code true} for "any method"
   */
  public boolean anyMethod() {
    return methods == null;
  }

  /**
   * Returns the effective coverage kinds.
   *
   * @return the sorted kinds, possibly empty
   */
  public List<CoverageKind> coverage() {
    return coverage;
  }

  /**
   * Returns the effective maximum assessment age.
   *
   * @return the smaller of the two maxima in seconds, or empty if neither side has one
   */
  public Optional<Long> maxAssessmentAgeSeconds() {
    return Optional.ofNullable(maxAssessmentAgeSeconds);
  }

  /**
   * Returns the effective evidence access level: the stricter of both sides, {@code summary} if
   * neither says anything.
   *
   * @return the level
   */
  public EvidenceAccess evidenceAccess() {
    return evidenceAccess;
  }

  /**
   * Tells whether no record can ever meet these constraints.
   *
   * @return {@code true} if an intersection of issuers, methods or coverage is empty
   */
  public boolean isUnsatisfiable() {
    return !unsatisfiableCauses.isEmpty();
  }

  /**
   * Returns every cause of unsatisfiability, in the order {@code allowedIssuers}, {@code
   * allowedMethods}, {@code allowedCoverage}.
   *
   * @return the causes; empty if the constraints are satisfiable
   */
  public List<UnsatisfiableCause> unsatisfiableCauses() {
    return unsatisfiableCauses;
  }

  /** The issuers of the policy's trusted-issuer entries, for admission messages. */
  List<String> policyIssuers() {
    return policyIssuers;
  }

  @Override
  public boolean equals(Object other) {
    return other instanceof EffectiveConstraints c
        && issuers.equals(c.issuers)
        && Objects.equals(methods, c.methods)
        && coverage.equals(c.coverage)
        && Objects.equals(maxAssessmentAgeSeconds, c.maxAssessmentAgeSeconds)
        && evidenceAccess == c.evidenceAccess
        && unsatisfiableCauses.equals(c.unsatisfiableCauses)
        && policyIssuers.equals(c.policyIssuers);
  }

  @Override
  public int hashCode() {
    return Objects.hash(
        issuers,
        methods,
        coverage,
        maxAssessmentAgeSeconds,
        evidenceAccess,
        unsatisfiableCauses,
        policyIssuers);
  }

  @Override
  public String toString() {
    return "EffectiveConstraints[issuers="
        + issuers
        + ", methods="
        + (methods == null ? "any" : methods.stream().map(ArtifactRef::id).toList())
        + ", coverage="
        + coverage.stream().map(CoverageKind::specName).toList()
        + ", maxAssessmentAgeSeconds="
        + maxAssessmentAgeSeconds
        + ", evidenceAccess="
        + evidenceAccess.specName()
        + ", unsatisfiable="
        + unsatisfiableCauses.stream().map(UnsatisfiableCause::member).toList()
        + "]";
  }
}
