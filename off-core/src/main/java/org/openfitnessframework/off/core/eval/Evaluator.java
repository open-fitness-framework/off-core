package org.openfitnessframework.off.core.eval;

import java.time.Instant;
import java.util.Collection;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;
import org.openfitnessframework.off.core.resolve.Resolution;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;
import org.openfitnessframework.off.core.value.Timestamps;
import org.openfitnessframework.off.core.value.Uris;

/**
 * The deterministic evaluator (OFF 0.3 §10, §11): turns a pinned evaluation request into a {@link
 * FitnessDecision}.
 *
 * <p>An evaluator is configured once with the resolver, the trust policies the application
 * authorizes, the supported assertion definitions, the limits and its own identity. It is immutable
 * and can run any number of evaluations; it is thread-safe if the resolver is.
 *
 * <p>{@link #evaluateWithInventory}, the combined call, returns the decision together with the
 * report inventory of the same run ({@link EvaluationResult}); {@link #evaluate} returns only the
 * decision. Both resolve the request, run steps 1–5 as {@link EvaluationPreparation} does and then,
 * for a prepared evaluation, steps 6–8 (§10.3–§10.5):
 *
 * <ul>
 *   <li><b>matching</b>: a record matches a requirement when its {@code definition} equals the
 *       requirement's {@code statement.definition} ({@code id} and digest) and its {@code
 *       parameters} are JCS-equal; a record with the same definition and other parameters is listed
 *       with {@code PARAMETERS_MISMATCH}, unless it exactly matches another requirement of the
 *       profile. A requirement whose definition is not supported is {@code UNKNOWN} with {@code
 *       UNSUPPORTED_DEFINITION};
 *   <li>reports excluded or quarantined in steps 2–5 are listed without {@code assertion} at the
 *       affected requirements: for an authenticated report the requirements whose definition one of
 *       its records uses ({@code report} = the payload {@code id}), otherwise every requirement
 *       ({@code report} = the {@code ArtifactRef} {@code id});
 *   <li><b>admission</b>: definition authorization, the record checks of the supported definition
 *       and the admission check under the requirement's effective constraints; every reason is kept
 *       ({@code UNAUTHORIZED_DEFINITION}, {@code INVALID_VALUE}, {@code UNIT_MISMATCH}, {@code
 *       INCONCLUSIVE}, {@code EXECUTION_ERROR}, {@code UNTRUSTED_ISSUER}, {@code
 *       METHOD_NOT_ALLOWED}, {@code COVERAGE_NOT_ALLOWED}, {@code INVALID_TIME}, {@code
 *       STALE_ASSESSMENT});
 *   <li>non-decisive admitted records are excluded with {@code EXECUTION_ERROR}, {@code
 *       INCONCLUSIVE}, {@code INAPPLICABLE} or {@code NOT_EXECUTED}; decisive values ({@code
 *       earl:passed} = {@code true}, {@code earl:failed} = {@code false}, a completed measurement's
 *       {@code value}) are compared with the condition exactly and listed as {@code PASS} or {@code
 *       FAIL}; a comparison that cannot be made excludes the record ({@code INVALID_VALUE}, {@code
 *       UNIT_MISMATCH});
 *   <li><b>outcomes</b>: {@code PASS} ({@code PREDICATE_SATISFIED}), {@code FAIL} ({@code
 *       PREDICATE_VIOLATED}), {@code CONFLICT} ({@code CONFLICTING_EVIDENCE}) or {@code UNKNOWN}
 *       ({@code NO_ADMISSIBLE_EVIDENCE} followed by the distinct non-decisive reasons); all {@code
 *       PASS} → {@code FIT}, any {@code FAIL} → {@code NOT_FIT}, otherwise {@code NOT_ASSESSABLE}.
 * </ul>
 *
 * <p>{@code limitations} starts with "Submitted-only evidence set; no discovery was performed." (or
 * the caller's evidence-set statement, see below) and "No revocation channel was checked."; an
 * error decision has exactly these two lines; a completed decision adds one line per requirement
 * with unsatisfiable effective constraints (profile order), one line per duplicate report (sorted)
 * and one line counting the applicable reports without a record for any requirement. Trace entries
 * are sorted by {@code report}, then {@code assertion} (absent first), so every order of {@code
 * reportResources} gives the same JCS bytes.
 *
 * <p><b>Evidence-set statement:</b> a caller that gathered the request's {@code reportResources}
 * itself, e.g. by searching a catalogue, passes one line that states how, through the overloads
 * {@link #evaluate(ArtifactRef, String, Instant, String)} and {@link
 * #evaluateWithInventory(ArtifactRef, String, Instant, String)}. The statement replaces the first
 * fixed line ({@link #SUBMITTED_ONLY}) in completed and error decisions alike; "No revocation
 * channel was checked." and every other line, the result, the traces and every other member stay as
 * without it. off-core writes the statement verbatim and does not interpret it. A valid statement
 * is not empty, has at least one character without the Unicode property White_Space and contains no
 * line terminator (U+000A, U+000D, U+0085, U+2028, U+2029), no other control character (general
 * category Cc) and no lone surrogate; an invalid one throws {@link IllegalArgumentException} before
 * anything is resolved. The caller is responsible for the statement not suggesting a more complete
 * search than was done (OFF 0.3 §10.5, §11). Calls without a statement give the same decisions as
 * off-core 0.2.0.
 *
 * <p><b>Memory:</b> each report's records are matched and admitted right after the report is
 * verified, and only the resulting trace entries are kept; the payload and the parsed credential
 * are dropped before the next report is read. Apart from the resolver's own copy, an evaluation
 * therefore holds at most one parsed report at a time. A plug-in receives the same {@link
 * org.openfitnessframework.off.core.model.AssertionRecord} and {@link
 * org.openfitnessframework.off.core.definition.ReportContext} as before.
 *
 * <p>Never throws because of the request, profile, policy or reports: every problem ends in the
 * decision. Uses no clock, network or global state; artifacts are read only through the resolver.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10, §11</a>
 */
public final class Evaluator {

  /** The first fixed line of {@code limitations} (§11). */
  public static final String SUBMITTED_ONLY =
      "Submitted-only evidence set; no discovery was performed.";

  /** The second fixed line of {@code limitations} (§11). */
  public static final String NO_REVOCATION = "No revocation channel was checked.";

  private final ArtifactResolver resolver;
  private final Set<ArtifactRef> authorizedPolicies;
  private final SupportedDefinitions definitions;
  private final EvaluationLimits limits;
  private final org.openfitnessframework.off.core.model.Evaluator identity;

  private Evaluator(
      ArtifactResolver resolver,
      Set<ArtifactRef> authorizedPolicies,
      SupportedDefinitions definitions,
      EvaluationLimits limits,
      org.openfitnessframework.off.core.model.Evaluator identity) {
    this.resolver = resolver;
    this.authorizedPolicies = authorizedPolicies;
    this.definitions = definitions;
    this.limits = limits;
    this.identity = identity;
  }

  /**
   * Creates an evaluator.
   *
   * @param resolver resolves the request, profile, policy and reports
   * @param authorizedPolicies the trust policies the application authorizes, at least one; copied
   * @param definitions the supported assertion definitions (PROJ-7)
   * @param limits the limits of each evaluation
   * @param identity the evaluator identity written into every decision ({@code id} absolute URI,
   *     non-empty {@code version}, valid by construction)
   * @return the evaluator
   * @throws IllegalArgumentException if {@code authorizedPolicies} is empty
   */
  public static Evaluator create(
      ArtifactResolver resolver,
      Collection<ArtifactRef> authorizedPolicies,
      SupportedDefinitions definitions,
      EvaluationLimits limits,
      org.openfitnessframework.off.core.model.Evaluator identity) {
    Objects.requireNonNull(resolver, "resolver");
    Objects.requireNonNull(definitions, "definitions");
    Objects.requireNonNull(limits, "limits");
    Objects.requireNonNull(identity, "identity");
    Set<ArtifactRef> authorized =
        Set.copyOf(Objects.requireNonNull(authorizedPolicies, "authorizedPolicies"));
    if (authorized.isEmpty()) {
      throw new IllegalArgumentException("at least one authorized trust policy is required");
    }
    return new Evaluator(resolver, authorized, definitions, limits, identity);
  }

  /**
   * Returns the evaluator identity written into every decision.
   *
   * @return the identity
   */
  public org.openfitnessframework.off.core.model.Evaluator identity() {
    return identity;
  }

  /**
   * Evaluates a pinned request (§10) and returns the decision (§11).
   *
   * <p>The decision has {@code id} = {@code decisionId}, {@code request} = {@code requestRef},
   * {@code decidedAt} = {@code decidedAt} and the configured evaluator identity. A request that is
   * not found or has another digest gives an error decision with {@code INVALID_REQUEST}, one over
   * the artifact limit an error decision with {@code RESOURCE_LIMIT}; every evaluation error of
   * steps 1–5 is copied unchanged.
   *
   * @param requestRef the pinned evaluation request
   * @param decisionId the decision identity, an absolute URI
   * @param decidedAt the time of the decision, whole seconds
   * @return the decision, always valid
   * @throws IllegalArgumentException if {@code decisionId} is not an absolute URI, {@code
   *     decidedAt} has fractional seconds or is out of the timestamp range, or the request is
   *     readable and its {@code evaluatedAt} is later than {@code decidedAt}
   * @throws OffException if the resolver fails with an I/O error
   */
  public FitnessDecision evaluate(ArtifactRef requestRef, String decisionId, Instant decidedAt) {
    return run(requestRef, decisionId, decidedAt, SUBMITTED_ONLY).decision();
  }

  /**
   * Evaluates a pinned request (§10) and returns the decision (§11), with a caller-stated evidence
   * set.
   *
   * <p>As {@link #evaluate(ArtifactRef, String, Instant)}, except that {@code limitations} starts
   * with {@code statement}, exactly as given, in place of {@link #SUBMITTED_ONLY}; this holds for
   * completed and error decisions. Every other line and every other member of the decision is the
   * same as without a statement. off-core does not interpret the statement; the caller is
   * responsible for it not suggesting a more complete search than was done (OFF 0.3 §10.5, §11).
   *
   * @param requestRef the pinned evaluation request
   * @param decisionId the decision identity, an absolute URI
   * @param decidedAt the time of the decision, whole seconds
   * @param statement one line stating how the request's {@code reportResources} were gathered: not
   *     empty, at least one character without the Unicode property White_Space, no line terminator
   *     (U+000A, U+000D, U+0085, U+2028, U+2029), no other control character (category Cc), no lone
   *     surrogate; written verbatim
   * @return the decision, always valid
   * @throws IllegalArgumentException if {@code statement} breaks one of these rules (checked before
   *     the resolver is called; the message names the rule and, unless the statement is empty or
   *     only white space, the index of the first offending character in UTF-16 code units), {@code
   *     decisionId} is not an absolute URI, {@code decidedAt} has fractional seconds or is out of
   *     the timestamp range, or the request is readable and its {@code evaluatedAt} is later than
   *     {@code decidedAt}
   * @throws OffException if the resolver fails with an I/O error
   */
  public FitnessDecision evaluate(
      ArtifactRef requestRef, String decisionId, Instant decidedAt, String statement) {
    return run(requestRef, decisionId, decidedAt, EvidenceSetStatement.require(statement))
        .decision();
  }

  /**
   * Evaluates a pinned request (§10) and returns the decision (§11) together with the report
   * inventory of the same run (the combined call).
   *
   * <p>The decision's JCS bytes equal those of {@link #evaluate} with the same arguments. For a
   * completed decision the result holds the inventory, equal to the inventory of {@link
   * EvaluationPreparation#prepare} for the same request: one entry per {@code reportResources}
   * entry, each authenticated report exposed as a {@link ReportSummary}. For an error decision
   * there is no inventory. The request, the profile, the policy and every distinct report are
   * resolved, verified and parsed exactly once, so a caller that needs both needs only this call.
   *
   * @param requestRef the pinned evaluation request
   * @param decisionId the decision identity, an absolute URI
   * @param decidedAt the time of the decision, whole seconds
   * @return the decision and, for a completed decision, the inventory
   * @throws IllegalArgumentException if {@code decisionId} is not an absolute URI, {@code
   *     decidedAt} has fractional seconds or is out of the timestamp range, or the request is
   *     readable and its {@code evaluatedAt} is later than {@code decidedAt}
   * @throws OffException if the resolver fails with an I/O error
   */
  public EvaluationResult evaluateWithInventory(
      ArtifactRef requestRef, String decisionId, Instant decidedAt) {
    return run(requestRef, decisionId, decidedAt, SUBMITTED_ONLY);
  }

  /**
   * The combined call with a caller-stated evidence set: returns the decision of {@link
   * #evaluate(ArtifactRef, String, Instant, String)} together with the report inventory of the same
   * run.
   *
   * <p>As {@link #evaluateWithInventory(ArtifactRef, String, Instant)}, except that the decision's
   * {@code limitations} starts with {@code statement}, exactly as given, in place of {@link
   * #SUBMITTED_ONLY}, in completed and error decisions. The decision's JCS bytes equal those of
   * {@link #evaluate(ArtifactRef, String, Instant, String)} with the same arguments; the inventory
   * is the same as without a statement; an error decision has no inventory. off-core does not
   * interpret the statement; the caller is responsible for it not suggesting a more complete search
   * than was done (OFF 0.3 §10.5, §11).
   *
   * @param requestRef the pinned evaluation request
   * @param decisionId the decision identity, an absolute URI
   * @param decidedAt the time of the decision, whole seconds
   * @param statement one line stating how the request's {@code reportResources} were gathered: not
   *     empty, at least one character without the Unicode property White_Space, no line terminator
   *     (U+000A, U+000D, U+0085, U+2028, U+2029), no other control character (category Cc), no lone
   *     surrogate; written verbatim
   * @return the decision and, for a completed decision, the inventory
   * @throws IllegalArgumentException if {@code statement} breaks one of these rules (checked before
   *     the resolver is called; the message names the rule and, unless the statement is empty or
   *     only white space, the index of the first offending character in UTF-16 code units), {@code
   *     decisionId} is not an absolute URI, {@code decidedAt} has fractional seconds or is out of
   *     the timestamp range, or the request is readable and its {@code evaluatedAt} is later than
   *     {@code decidedAt}
   * @throws OffException if the resolver fails with an I/O error
   */
  public EvaluationResult evaluateWithInventory(
      ArtifactRef requestRef, String decisionId, Instant decidedAt, String statement) {
    return run(requestRef, decisionId, decidedAt, EvidenceSetStatement.require(statement));
  }

  private EvaluationResult run(
      ArtifactRef requestRef, String decisionId, Instant decidedAt, String firstLimitation) {
    Objects.requireNonNull(requestRef, "requestRef");
    Objects.requireNonNull(decisionId, "decisionId");
    Objects.requireNonNull(decidedAt, "decidedAt");
    if (!Uris.isAbsolute(decisionId)) {
      throw new IllegalArgumentException("decisionId must be an absolute URI: " + decisionId);
    }
    Timestamps.format(decidedAt); // throws IllegalArgumentException for an invalid timestamp
    Header header = new Header(decisionId, requestRef, identity, decidedAt, firstLimitation);

    VerifiedResolution resolution =
        VerifiedResolution.of(resolver).withMaxBytes(limits.maxArtifactBytes());
    byte[] bytes;
    switch (resolution.resolve(requestRef)) {
      case Resolution.Verified verified -> bytes = verified.bytes();
      case Resolution.NotFound notFound -> {
        return EvaluationResult.error(
            error(header, InputStep.INVALID_REQUEST, "NOT_FOUND", notFound.message()));
      }
      case Resolution.DigestMismatch mismatch -> {
        return EvaluationResult.error(
            error(header, InputStep.INVALID_REQUEST, "DIGEST_MISMATCH", mismatch.message()));
      }
      case Resolution.ResourceLimit limit -> {
        return EvaluationResult.error(
            error(header, InputStep.RESOURCE_LIMIT, "RESOURCE_LIMIT", limit.message()));
      }
    }

    EvaluationPreparation.Run run;
    EvaluationRequest request = readable(bytes);
    if (request == null) {
      // an unreadable request always ends in an evaluation error of step 1
      run =
          EvaluationPreparation.Run.of(
              EvaluationPreparation.prepare(
                  bytes, resolver, authorizedPolicies, definitions, limits));
    } else {
      if (request.evaluatedAt().isAfter(decidedAt)) {
        throw new IllegalArgumentException(
            "decidedAt "
                + Timestamps.format(decidedAt)
                + " precedes the request's evaluatedAt "
                + Timestamps.format(request.evaluatedAt())
                + " (§11)");
      }
      run =
          EvaluationPreparation.run(
              request, resolver, authorizedPolicies, definitions, limits, true);
    }
    return switch (run.result()) {
      case EvaluationError e -> EvaluationResult.error(errorDecision(header, e.errors()));
      case PreparedEvaluation p ->
          EvaluationResult.completed(
              DecisionSteps.decide(header, p, Objects.requireNonNull(run.steps()), run.findings()),
              p.inventory());
    };
  }

  /** The request model if the bytes are a valid request within the document limit. */
  private @Nullable EvaluationRequest readable(byte[] bytes) {
    if (bytes.length > limits.documentLimits().maxDocumentBytes()) {
      return null;
    }
    Validation<EvaluationRequest> parsed = EvaluationRequest.read(bytes, limits.documentLimits());
    return parsed.isValid() ? parsed.value() : null;
  }

  private static FitnessDecision error(Header header, String code, String fine, String message) {
    return errorDecision(
        header,
        List.of(
            new DecisionError(
                code, "request " + header.request().id() + ": " + fine + ": " + message)));
  }

  /** §10.1, §11: an evaluation error. */
  static FitnessDecision errorDecision(Header header, List<DecisionError> errors) {
    return new FitnessDecision(
        header.id(),
        header.request(),
        header.evaluator(),
        header.decidedAt(),
        EvaluationStatus.ERROR,
        null,
        List.of(),
        errors,
        List.of(header.firstLimitation(), NO_REVOCATION));
  }

  /**
   * The members every decision takes from the caller and the configuration; {@code firstLimitation}
   * is {@link #SUBMITTED_ONLY} or the caller's evidence-set statement.
   */
  record Header(
      String id,
      ArtifactRef request,
      org.openfitnessframework.off.core.model.Evaluator evaluator,
      Instant decidedAt,
      String firstLimitation) {}
}
