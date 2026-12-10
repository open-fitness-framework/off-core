package org.openfitnessframework.off.core.trust;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.TreeSet;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Assessment;
import org.openfitnessframework.off.core.model.CoverageKind;
import org.openfitnessframework.off.core.model.EvidenceAccess;
import org.openfitnessframework.off.core.model.EvidenceConstraints;
import org.openfitnessframework.off.core.model.FitnessReport;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.model.TrustedIssuer;
import org.openfitnessframework.off.core.value.Timestamps;

/**
 * The semantics of the local trust policy as pure functions (OFF 0.3 §5.3, §8.2).
 *
 * <ul>
 *   <li>{@link #keyLookup}: the keys the policy pins, for {@link
 *       org.openfitnessframework.off.core.jose.ReportVerifier};
 *   <li>{@link #authorizeDefinition}: may the report's issuer assert the record's definition
 *       ({@code UNAUTHORIZED_DEFINITION});
 *   <li>{@link #effectiveConstraints}: the evidence constraints of a requirement combined with the
 *       policy, marked unsatisfiable with every cause when an intersection is empty;
 *   <li>{@link #checkAdmission}: does a record meet the effective constraints ({@code
 *       UNTRUSTED_ISSUER}, {@code METHOD_NOT_ALLOWED}, {@code COVERAGE_NOT_ALLOWED}, {@code
 *       STALE_ASSESSMENT}, {@code INVALID_TIME}).
 * </ul>
 *
 * <p>Whether the application authorized the policy, credential validity, subject matching and
 * deduplication are steps of the evaluation (PROJ-9). All functions are deterministic, independent
 * of locale and time zone, and use no clock: {@code evaluatedAt} is passed in. The credential
 * passed in must already be authenticated ({@link
 * org.openfitnessframework.off.core.jose.VerifiedReport#credential()}).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §5.3, §8.2</a>
 */
public final class TrustPolicies {

  /** The coverage both sides default to when they do not list {@code allowedCoverage} (§5.3). */
  private static final List<CoverageKind> DEFAULT_COVERAGE = List.of(CoverageKind.COMPLETE);

  private static final Comparator<ArtifactRef> REF_ORDER =
      Comparator.comparing(ArtifactRef::id)
          .thenComparing(r -> r.digest().algorithm())
          .thenComparing(r -> r.digest().value());

  private static final Comparator<CoverageKind> COVERAGE_ORDER =
      Comparator.comparing(CoverageKind::specName);

  private TrustPolicies() {}

  /**
   * Creates the key lookup over the keys a policy pins (§8.2).
   *
   * @param policy a valid policy
   * @return an immutable, thread-safe lookup matching issuer and key {@code id} exactly, {@code
   *     ES256} only
   */
  public static TrustPolicyKeyLookup keyLookup(TrustPolicy policy) {
    return TrustPolicyKeyLookup.of(policy);
  }

  /**
   * Checks whether the report's issuer may assert the record's definition (§8.2).
   *
   * <p>Authorized exactly when the record's {@code definition} equals (same {@code id} and digest)
   * an entry of {@code allowedDefinitions} of the trusted-issuer entry whose {@code issuer} equals
   * the credential's {@code issuer}. Entries of other issuers are never consulted.
   *
   * <p>Reason code: {@code UNAUTHORIZED_DEFINITION}.
   *
   * @param policy the policy
   * @param credential the authenticated credential
   * @param record one of the credential's records
   * @return passed, or one {@code UNAUTHORIZED_DEFINITION} reason
   * @throws IllegalArgumentException if the record is not one of the credential's records
   */
  public static TrustCheck authorizeDefinition(
      TrustPolicy policy, FitnessReportCredential credential, AssertionRecord record) {
    Objects.requireNonNull(policy, "policy");
    requireRecordOf(credential, record);
    String issuer = credential.issuer();
    Optional<TrustedIssuer> trusted =
        policy.trustedIssuers().stream().filter(t -> t.issuer().equals(issuer)).findFirst();
    if (trusted.isPresent() && trusted.get().allowedDefinitions().contains(record.definition())) {
      return TrustCheck.passed();
    }
    String why =
        trusted.isPresent()
            ? "is not in the allowedDefinitions of issuer " + issuer
            : "cannot be authorized: " + issuer + " is not a trusted issuer of the policy";
    return new TrustCheck(
        List.of(
            new TrustReason(
                TrustReasonCode.UNAUTHORIZED_DEFINITION,
                "definition "
                    + describe(record.definition())
                    + " of record "
                    + record.id()
                    + " "
                    + why)));
  }

  /**
   * Combines the evidence constraints of a requirement with the policy (§5.3, §8.2).
   *
   * <ul>
   *   <li>issuers: the policy's trusted issuers ∩ the requirement's {@code allowedIssuers} (all
   *       policy issuers if absent);
   *   <li>methods: policy {@code allowedMethods} ∩ requirement {@code allowedMethods}, a missing
   *       side adding no restriction, both missing meaning "any method";
   *   <li>coverage: policy {@code allowedCoverage} ∩ requirement {@code allowedCoverage}, each
   *       defaulting to {@code ["complete"]};
   *   <li>maximum age: the smaller of both, the present one if only one is given, none if neither;
   *   <li>{@code evidenceAccess}: the stricter of both, {@code summary} if neither is given.
   * </ul>
   *
   * <p>Each empty intersection marks the result unsatisfiable with its cause; nothing is widened.
   *
   * @param policy the policy
   * @param requirement the requirement
   * @return the effective constraints, independent of the order of array entries
   */
  public static EffectiveConstraints effectiveConstraints(
      TrustPolicy policy, Requirement requirement) {
    Objects.requireNonNull(policy, "policy");
    Objects.requireNonNull(requirement, "requirement");
    EvidenceConstraints profile = requirement.evidence();
    List<UnsatisfiableCause> causes = new ArrayList<>();

    List<String> policyIssuers =
        sorted(policy.trustedIssuers().stream().map(TrustedIssuer::issuer).toList(), null);
    List<String> profileIssuers = profile == null ? null : profile.allowedIssuers();
    List<String> issuers =
        profileIssuers == null ? policyIssuers : intersect(policyIssuers, profileIssuers, null);
    if (issuers.isEmpty()) {
      causes.add(
          new UnsatisfiableCause(
              "allowedIssuers",
              "allowedIssuers of the profile names no trusted issuer of the policy"));
    }

    List<ArtifactRef> policyMethods = policy.allowedMethods();
    List<ArtifactRef> profileMethods = profile == null ? null : profile.allowedMethods();
    List<ArtifactRef> methods;
    if (policyMethods == null) {
      methods = profileMethods == null ? null : sorted(profileMethods, REF_ORDER);
    } else if (profileMethods == null) {
      methods = sorted(policyMethods, REF_ORDER);
    } else {
      methods = intersect(policyMethods, profileMethods, REF_ORDER);
    }
    if (methods != null && methods.isEmpty()) {
      causes.add(
          new UnsatisfiableCause(
              "allowedMethods", "allowedMethods of profile and policy have no common entry"));
    }

    List<CoverageKind> coverage =
        intersect(
            orDefault(policy.allowedCoverage()),
            orDefault(profile == null ? null : profile.allowedCoverage()),
            COVERAGE_ORDER);
    if (coverage.isEmpty()) {
      causes.add(
          new UnsatisfiableCause(
              "allowedCoverage", "allowedCoverage of profile and policy have no common entry"));
    }

    Long maxAge =
        smaller(
            policy.maxAssessmentAgeSeconds(),
            profile == null ? null : profile.maxAssessmentAgeSeconds());
    EvidenceAccess access =
        stricter(policy.evidenceAccess(), profile == null ? null : profile.evidenceAccess());

    return new EffectiveConstraints(
        issuers, methods, coverage, maxAge, access, causes, policyIssuers);
  }

  /**
   * Checks whether a record of an authenticated report meets effective constraints (§5.3, §8.2,
   * §10.2, §10.3).
   *
   * <p>Only the report's {@code issuer}, {@code assessment.method}, {@code coverage.kind} and
   * {@code assessment.endedAt} are looked at, never values or outcomes, so every record of a report
   * gets the same result for the same constraints. All checks run, also for unsatisfiable
   * constraints, and every failure is returned in this order:
   *
   * <ol>
   *   <li>{@code UNTRUSTED_ISSUER}: the issuer is not an effective issuer;
   *   <li>{@code METHOD_NOT_ALLOWED}: the method is not an effective method (exact {@code
   *       ArtifactRef}); never with "any method";
   *   <li>{@code COVERAGE_NOT_ALLOWED}: the coverage kind is not an effective coverage kind;
   *   <li>{@code INVALID_TIME}: {@code endedAt} is later than {@code evaluatedAt}; otherwise {@code
   *       STALE_ASSESSMENT}: {@code evaluatedAt} − {@code endedAt} in whole seconds exceeds the
   *       maximum age (an age equal to the maximum is admitted).
   * </ol>
   *
   * @param constraints the effective constraints of the record's requirement
   * @param credential the authenticated credential
   * @param record one of the credential's records
   * @param evaluatedAt the evaluation time, whole seconds
   * @return admitted, or all failed reasons
   * @throws IllegalArgumentException if the record is not one of the credential's records, or
   *     {@code evaluatedAt} has a fraction of a second
   */
  public static TrustCheck checkAdmission(
      EffectiveConstraints constraints,
      FitnessReportCredential credential,
      AssertionRecord record,
      Instant evaluatedAt) {
    Objects.requireNonNull(constraints, "constraints");
    requireRecordOf(credential, record);
    Objects.requireNonNull(evaluatedAt, "evaluatedAt");
    if (evaluatedAt.getNano() != 0) {
      throw new IllegalArgumentException(
          "evaluatedAt must be whole seconds (§4.2), got " + evaluatedAt);
    }
    FitnessReport report = credential.offReport();
    Assessment assessment = report.assessment();
    List<TrustReason> reasons = new ArrayList<>();

    String issuer = credential.issuer();
    if (!constraints.issuers().contains(issuer)) {
      String why =
          constraints.policyIssuers().contains(issuer)
              ? " is excluded by the profile's allowedIssuers"
              : " is not a trusted issuer of the policy";
      reasons.add(new TrustReason(TrustReasonCode.UNTRUSTED_ISSUER, "issuer " + issuer + why));
    }

    Optional<List<ArtifactRef>> methods = constraints.methods();
    if (methods.isPresent() && !methods.get().contains(assessment.method())) {
      reasons.add(
          new TrustReason(
              TrustReasonCode.METHOD_NOT_ALLOWED,
              "assessment method " + describe(assessment.method()) + " is not allowed"));
    }

    CoverageKind kind = report.coverage().kind();
    if (!constraints.coverage().contains(kind)) {
      reasons.add(
          new TrustReason(
              TrustReasonCode.COVERAGE_NOT_ALLOWED,
              "coverage " + kind.specName() + " is not allowed"));
    }

    Instant endedAt = assessment.endedAt();
    Optional<Long> maxAge = constraints.maxAssessmentAgeSeconds();
    if (endedAt.isAfter(evaluatedAt)) {
      reasons.add(
          new TrustReason(
              TrustReasonCode.INVALID_TIME,
              "assessment.endedAt "
                  + Timestamps.format(endedAt)
                  + " is later than evaluatedAt "
                  + Timestamps.format(evaluatedAt)));
    } else if (maxAge.isPresent()) {
      long age = evaluatedAt.getEpochSecond() - endedAt.getEpochSecond();
      if (age > maxAge.get()) {
        reasons.add(
            new TrustReason(
                TrustReasonCode.STALE_ASSESSMENT,
                "assessment age "
                    + age
                    + " s exceeds the maximum of "
                    + maxAge.get()
                    + " s (endedAt "
                    + Timestamps.format(endedAt)
                    + ")"));
      }
    }
    return reasons.isEmpty() ? TrustCheck.passed() : new TrustCheck(reasons);
  }

  @SuppressWarnings("ReferenceEquality") // identity first on purpose, then value equality
  private static void requireRecordOf(FitnessReportCredential credential, AssertionRecord record) {
    Objects.requireNonNull(credential, "credential");
    Objects.requireNonNull(record, "record");
    List<AssertionRecord> records = credential.offReport().assertions();
    // the evaluator passes the credential's own record: an identity scan avoids comparing records
    // deeply, which made the check quadratic for reports with many records (PROJ-18)
    for (AssertionRecord r : records) {
      if (r == record) {
        return;
      }
    }
    if (!records.contains(record)) {
      throw new IllegalArgumentException(
          "record " + record.id() + " is not a record of report " + credential.id());
    }
  }

  private static String describe(ArtifactRef ref) {
    return ref.id() + " (" + ref.digest().algorithm() + ":" + ref.digest().value() + ")";
  }

  private static List<CoverageKind> orDefault(@Nullable List<CoverageKind> coverage) {
    return coverage == null ? DEFAULT_COVERAGE : coverage;
  }

  /** Deduplicated and sorted; natural (string) order when the comparator is {@code null}. */
  private static <T> List<T> sorted(List<T> values, @Nullable Comparator<? super T> order) {
    TreeSet<T> set = new TreeSet<>(order);
    set.addAll(values);
    return List.copyOf(set);
  }

  private static <T> List<T> intersect(
      List<T> left, List<T> right, @Nullable Comparator<? super T> order) {
    TreeSet<T> set = new TreeSet<>(order);
    set.addAll(left);
    set.retainAll(right);
    return List.copyOf(set);
  }

  private static @Nullable Long smaller(@Nullable Long a, @Nullable Long b) {
    if (a == null) {
      return b;
    }
    return b == null ? a : Math.min(a, b);
  }

  /**
   * The stricter access level; the core knows only {@code summary}, {@code retrievable} (E2) would
   * be stricter. Declaration order of {@link EvidenceAccess} is the strictness order.
   */
  private static EvidenceAccess stricter(@Nullable EvidenceAccess a, @Nullable EvidenceAccess b) {
    EvidenceAccess result = EvidenceAccess.SUMMARY;
    if (a != null && a.compareTo(result) > 0) {
      result = a;
    }
    if (b != null && b.compareTo(result) > 0) {
      result = b;
    }
    return result;
  }
}
