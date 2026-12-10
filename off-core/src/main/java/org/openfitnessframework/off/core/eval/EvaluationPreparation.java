package org.openfitnessframework.off.core.eval;

import java.util.Collection;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;
import org.openfitnessframework.off.core.model.EvaluationRequest;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;
import org.openfitnessframework.off.core.resolve.VerifiedResolution;
import org.openfitnessframework.off.core.trust.TrustPolicies;
import org.openfitnessframework.off.core.trust.TrustPolicyKeyLookup;

/**
 * Steps 1–5 of the deterministic evaluation (OFF 0.3 §10.1, §10.2): validates and resolves the
 * inputs, then authenticates and checks every submitted report.
 *
 * <p><b>Step 1</b> (§10.1) collects every input error, ordered request, policy, profile,
 * cross-checks:
 *
 * <ul>
 *   <li>request bytes over the document limit, or more {@code reportResources} than allowed → only
 *       {@code RESOURCE_LIMIT}, nothing is resolved;
 *   <li>an invalid request → {@code INVALID_REQUEST}, declared extensions → {@code
 *       UNSUPPORTED_EXTENSION}; profile and policy are then not resolved;
 *   <li>a {@code trustPolicy} that is not one of the authorized {@code ArtifactRef}s (exact {@code
 *       id} and digest) → {@code POLICY_UNAVAILABLE} without resolving it; an authorized policy
 *       that is not found, has another digest, exceeds the artifact limit or is invalid → {@code
 *       POLICY_UNAVAILABLE}; declared extensions → {@code UNSUPPORTED_EXTENSION};
 *   <li>a profile that is not found, has another digest, is invalid or has a requirement that
 *       contradicts a supported definition → {@code INVALID_PROFILE}; over the artifact limit →
 *       {@code RESOURCE_LIMIT}; declared extensions → {@code UNSUPPORTED_EXTENSION};
 *   <li>only when profile and policy are both valid: {@code purpose} differing from the profile's
 *       {@code purpose.id}, or {@code requiredExtensions} differing from the union of the profile's
 *       and the policy's → {@code INVALID_REQUEST}.
 * </ul>
 *
 * <p>The {@code id} inside the profile or policy is not compared with the {@code id} of the {@code
 * ArtifactRef} that pinned it; the digest binds the content.
 *
 * <p><b>Steps 2–5</b> (§10.2) give every {@code reportResources} entry exactly one {@link
 * InventoryEntry}, in the request's order:
 *
 * <ol>
 *   <li>resolve with the artifact limit (not found → {@code REPORT_UNAVAILABLE}, off-core's interim
 *       code, see <a
 *       href="https://github.com/open-fitness-framework/off-specification/issues/19">off-specification#19</a>;
 *       {@code DIGEST_MISMATCH}; {@code RESOURCE_LIMIT}) and verify with {@link
 *       org.openfitnessframework.off.core.jose.ReportVerifier} and the policy's key lookup ({@code
 *       INVALID_SIGNATURE}, {@code UNTRUSTED_ISSUER}, {@code INVALID_VALUE} or {@code INVALID_TIME}
 *       for a structurally invalid payload, {@code UNSUPPORTED_EXTENSION} for declared extensions).
 *       The first failure excludes the report with exactly that reason;
 *   <li>subject and scope: {@code SUBJECT_MISMATCH}, {@code SCOPE_MISMATCH};
 *   <li>time: {@code NOT_YET_VALID} ({@code evaluatedAt} before {@code validFrom}), {@code EXPIRED}
 *       ({@code evaluatedAt} at or after {@code validUntil}), {@code INVALID_TIME} ({@code
 *       issuedAt} after {@code evaluatedAt}; {@code startedAt} after {@code endedAt} or {@code
 *       endedAt} after {@code issuedAt} make the payload invalid in step 2, also {@code
 *       INVALID_TIME}); steps 3 and 4 record all their reasons;
 *   <li>duplicates and equivocation among all authenticated reports: the same {@code ArtifactRef}
 *       or JCS-equal payloads with the same issuer and {@code id} count once (the primary sorts
 *       first by digest value, then {@code id}); different payloads with the same issuer and {@code
 *       id} are all quarantined with {@code REPORT_ID_EQUIVOCATION}. {@code corrects} has no
 *       effect.
 * </ol>
 *
 * <p>Verified bytes of profile, policy and each distinct report are counted; a total over {@link
 * EvaluationLimits#maxTotalResolvedBytes()} gives only the evaluation error {@code RESOURCE_LIMIT}.
 * Freshness, matching and admission are later steps.
 *
 * <p>Never throws because of inputs. Uses no clock, network or global state; artifacts are read
 * only through the resolver. Thread-safe if the resolver is.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §10.1,
 *     §10.2</a>
 */
public final class EvaluationPreparation {

  private EvaluationPreparation() {}

  /**
   * Prepares an evaluation from request bytes.
   *
   * @param request the request document bytes; not modified
   * @param resolver resolves profile, policy and reports
   * @param authorizedPolicies the trust policies the application authorizes, at least one
   * @param definitions the supported definitions (PROJ-7)
   * @param limits the limits of the evaluation
   * @return an evaluation error or the prepared evaluation
   * @throws IllegalArgumentException if {@code authorizedPolicies} is empty
   * @throws OffException if the resolver fails with an I/O error
   */
  public static PreparationResult prepare(
      byte[] request,
      ArtifactResolver resolver,
      Collection<ArtifactRef> authorizedPolicies,
      SupportedDefinitions definitions,
      EvaluationLimits limits) {
    Objects.requireNonNull(request, "request");
    Set<ArtifactRef> authorized = checkArguments(resolver, authorizedPolicies, definitions, limits);
    if (request.length > limits.documentLimits().maxDocumentBytes()) {
      return new EvaluationError(
          List.of(
              new DecisionError(
                  InputStep.RESOURCE_LIMIT,
                  "request: RESOURCE_LIMIT at \"\": the request has "
                      + request.length
                      + " bytes, more than the limit of "
                      + limits.documentLimits().maxDocumentBytes())));
    }
    Validation<EvaluationRequest> parsed = EvaluationRequest.read(request, limits.documentLimits());
    if (!parsed.isValid()) {
      return new EvaluationError(InputStep.requestErrors(parsed.violations()));
    }
    return run(parsed.value(), resolver, authorized, definitions, limits, false).result();
  }

  /**
   * Prepares an evaluation from a request model (valid by construction).
   *
   * @param request the request
   * @param resolver resolves profile, policy and reports
   * @param authorizedPolicies the trust policies the application authorizes, at least one
   * @param definitions the supported definitions (PROJ-7)
   * @param limits the limits of the evaluation
   * @return an evaluation error or the prepared evaluation
   * @throws IllegalArgumentException if {@code authorizedPolicies} is empty
   * @throws OffException if the resolver fails with an I/O error
   */
  public static PreparationResult prepare(
      EvaluationRequest request,
      ArtifactResolver resolver,
      Collection<ArtifactRef> authorizedPolicies,
      SupportedDefinitions definitions,
      EvaluationLimits limits) {
    Objects.requireNonNull(request, "request");
    Set<ArtifactRef> authorized = checkArguments(resolver, authorizedPolicies, definitions, limits);
    return run(request, resolver, authorized, definitions, limits, false).result();
  }

  private static Set<ArtifactRef> checkArguments(
      ArtifactResolver resolver,
      Collection<ArtifactRef> authorizedPolicies,
      SupportedDefinitions definitions,
      EvaluationLimits limits) {
    Objects.requireNonNull(resolver, "resolver");
    Objects.requireNonNull(definitions, "definitions");
    Objects.requireNonNull(limits, "limits");
    Set<ArtifactRef> authorized = Set.copyOf(authorizedPolicies);
    if (authorized.isEmpty()) {
      throw new IllegalArgumentException("at least one authorized trust policy is required");
    }
    return authorized;
  }

  /**
   * The result of steps 1–5 and, for the evaluator, the findings of steps 6 and 7 per report.
   *
   * @param result the evaluation error or the prepared evaluation
   * @param steps the matching and admission rules, or {@code null} if not collected or not prepared
   * @param findings the findings of every authenticated report, by its {@code ArtifactRef}
   */
  record Run(
      PreparationResult result,
      @Nullable RecordSteps steps,
      Map<ArtifactRef, RecordSteps.Findings> findings) {

    static Run of(PreparationResult result) {
      return new Run(result, null, Map.of());
    }
  }

  /**
   * Steps 1–5 on a request model; if collecting, also steps 6 and 7 per report right after it is
   * verified, so that no parsed report stays reachable (PROJ-18).
   *
   * @param collect whether to collect the findings of steps 6 and 7 (the evaluator)
   */
  static Run run(
      EvaluationRequest request,
      ArtifactResolver resolver,
      Set<ArtifactRef> authorized,
      SupportedDefinitions definitions,
      EvaluationLimits limits,
      boolean collect) {
    int reports = request.reportResources().size();
    if (reports > limits.maxReportResources()) {
      return Run.of(
          new EvaluationError(
              List.of(
                  new DecisionError(
                      InputStep.RESOURCE_LIMIT,
                      "request: RESOURCE_LIMIT at \"/reportResources\": "
                          + reports
                          + " reportResources, more than the limit of "
                          + limits.maxReportResources()))));
    }
    VerifiedResolution resolution =
        VerifiedResolution.of(resolver).withMaxBytes(limits.maxArtifactBytes());
    ByteBudget budget = new ByteBudget(limits.maxTotalResolvedBytes());

    InputStep step = new InputStep(request, authorized, definitions, limits, resolution, budget);
    InputStep.Inputs inputs = step.run();
    if (budget.isExceeded()) {
      return Run.of(totalLimit(budget));
    }
    if (inputs == null) {
      return Run.of(new EvaluationError(step.errors()));
    }

    TrustPolicyKeyLookup lookup = TrustPolicies.keyLookup(inputs.policy());
    RecordSteps steps =
        collect
            ? new RecordSteps(
                inputs.profile().profile(), inputs.policy(), definitions, request.evaluatedAt())
            : null;
    Map<ArtifactRef, RecordSteps.Findings> findings = new HashMap<>();
    List<InventoryEntry> inventory =
        ReportSteps.inventory(
            request, lookup, resolution, limits.documentLimits(), budget, steps, findings);
    if (inventory == null) {
      return Run.of(totalLimit(budget));
    }
    return new Run(
        new PreparedEvaluation(request, inputs.profile(), inputs.policy(), inventory),
        steps,
        findings);
  }

  /** §10.1: resource-limit termination is an evaluation error, never a partial result (AC-27). */
  private static EvaluationError totalLimit(ByteBudget budget) {
    return new EvaluationError(
        List.of(
            new DecisionError(
                InputStep.RESOURCE_LIMIT,
                "evaluation: RESOURCE_LIMIT at \"\": the resolved artifacts exceed the total limit"
                    + " of "
                    + budget.max()
                    + " bytes")));
  }
}
