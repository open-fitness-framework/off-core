package org.openfitnessframework.off.core.eval;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.RecordCheck;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessProfile;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.trust.EffectiveConstraints;
import org.openfitnessframework.off.core.trust.TrustPolicies;
import org.openfitnessframework.off.core.value.TypedValue;

/**
 * Steps 6 and 7 (§10.3, §10.4) for the records of one report at a time: matching and admission.
 *
 * <p>An evaluation runs these steps for every report right after it has been verified and checked
 * (steps 2–4), and keeps only the resulting trace entries ({@link Findings}); the parsed report is
 * then dropped. This keeps at most one parsed report reachable during an evaluation (PROJ-18). The
 * rules are those of {@link Evaluator}; only the loop order is per report instead of per
 * requirement. Trace entries are sorted when the decision is built, and outcomes depend only on the
 * set of entries, so the decision is the same.
 */
final class RecordSteps {

  private final SupportedDefinitions definitions;
  private final TrustPolicy policy;
  private final Instant evaluatedAt;
  private final List<Requirement> requirements;
  private final List<EffectiveConstraints> constraints = new ArrayList<>();
  private final List<StatementKey> requirementKeys = new ArrayList<>();
  private final boolean[] supported;

  /** The requirement ids per statement (definition and JCS parameters), for exact matching. */
  private final Map<StatementKey, Set<String>> statements = new HashMap<>();

  /** The requirement indexes per definition, in profile order. */
  private final Map<ArtifactRef, List<Integer>> byDefinition = new HashMap<>();

  /**
   * A statement: the definition and the JCS text of the parameters ({@code null} if the parameters
   * cannot be written as JCS; such parameters never match).
   */
  private record StatementKey(ArtifactRef definition, @Nullable String parameters) {

    static StatementKey of(ArtifactRef definition, JsonObject parameters) {
      Validation<byte[]> jcs = Jcs.write(parameters);
      return new StatementKey(
          definition, jcs.isValid() ? new String(jcs.value(), StandardCharsets.UTF_8) : null);
    }

    boolean matches(StatementKey other) {
      return parameters != null && equals(other);
    }
  }

  /**
   * What steps 6 and 7 found in one report for one requirement.
   *
   * @param accepted the accepted trace entries
   * @param excluded the excluded trace entries
   * @param nonDecisive the non-decisive reasons of admitted records
   */
  record RequirementFindings(
      List<AcceptedTraceEntry> accepted,
      List<ExcludedTraceEntry> excluded,
      Set<DecisionSteps.NonDecisive> nonDecisive) {}

  /**
   * What the evaluation keeps of one authenticated report.
   *
   * @param usedDefinitions the definitions of requirements that records of the report use
   * @param perRequirement the findings per requirement index if the report passed steps 3 and 4,
   *     otherwise {@code null}
   */
  record Findings(
      Set<ArtifactRef> usedDefinitions, @Nullable List<RequirementFindings> perRequirement) {}

  RecordSteps(
      FitnessProfile profile,
      TrustPolicy policy,
      SupportedDefinitions definitions,
      Instant evaluatedAt) {
    this.definitions = definitions;
    this.policy = policy;
    this.evaluatedAt = evaluatedAt;
    this.requirements = profile.requirements();
    this.supported = new boolean[requirements.size()];
    for (int i = 0; i < requirements.size(); i++) {
      Requirement requirement = requirements.get(i);
      StatementKey key =
          StatementKey.of(
              requirement.statement().definition(), requirement.statement().parameters());
      requirementKeys.add(key);
      statements.computeIfAbsent(key, k -> new HashSet<>()).add(requirement.id());
      byDefinition
          .computeIfAbsent(requirement.statement().definition(), k -> new ArrayList<>())
          .add(i);
      constraints.add(TrustPolicies.effectiveConstraints(policy, requirement));
      supported[i] = definitions.isSupported(requirement.statement().definition());
    }
  }

  /** Returns the requirements of the profile, in profile order. */
  List<Requirement> requirements() {
    return requirements;
  }

  /** Returns the effective constraints of the requirement at an index. */
  EffectiveConstraints constraints(int index) {
    return constraints.get(index);
  }

  /** Tells whether the definition of the requirement at an index is supported. */
  boolean supported(int index) {
    return supported[index];
  }

  /**
   * The findings of an authenticated report.
   *
   * @param credential the authenticated credential
   * @param applicable whether the report passed steps 3 and 4; only then are its records matched
   *     and admitted
   * @return the findings
   */
  Findings findings(FitnessReportCredential credential, boolean applicable) {
    Set<ArtifactRef> used = new LinkedHashSet<>();
    List<AssertionRecord> records = credential.offReport().assertions();
    for (AssertionRecord record : records) {
      if (byDefinition.containsKey(record.definition())) {
        used.add(record.definition());
      }
    }
    if (!applicable) {
      return new Findings(Set.copyOf(used), null);
    }
    List<RequirementFindings> found = new ArrayList<>(requirements.size());
    for (int i = 0; i < requirements.size(); i++) {
      found.add(
          new RequirementFindings(
              new ArrayList<>(),
              new ArrayList<>(),
              EnumSet.noneOf(DecisionSteps.NonDecisive.class)));
    }
    ReportContext context = ReportContext.of(credential.offReport());
    for (AssertionRecord record : records) {
      List<Integer> indexes = byDefinition.get(record.definition());
      if (indexes == null) {
        continue;
      }
      StatementKey key = StatementKey.of(record.definition(), record.parameters());
      for (int i : indexes) {
        RequirementFindings into = found.get(i);
        if (!key.matches(requirementKeys.get(i))) {
          if (!matchesOther(key, requirements.get(i))) {
            into.excluded()
                .add(
                    new ExcludedTraceEntry(
                        credential.id(), record.id(), List.of(DecisionSteps.PARAMETERS_MISMATCH)));
          }
          continue;
        }
        if (!supported[i]) {
          into.excluded()
              .add(
                  new ExcludedTraceEntry(
                      credential.id(), record.id(), List.of(DecisionSteps.UNSUPPORTED_DEFINITION)));
          continue;
        }
        admit(requirements.get(i), constraints.get(i), credential, context, record, into);
      }
    }
    return new Findings(Set.copyOf(used), found);
  }

  /** §10.3: the record exactly matches another requirement of the profile. */
  private boolean matchesOther(StatementKey key, Requirement self) {
    if (key.parameters() == null) {
      return false;
    }
    Set<String> ids = statements.getOrDefault(key, Set.of());
    return ids.size() > (ids.contains(self.id()) ? 1 : 0);
  }

  // ---------------------------------------------------------------- step 7: admission

  private void admit(
      Requirement requirement,
      EffectiveConstraints constraints,
      FitnessReportCredential credential,
      ReportContext context,
      AssertionRecord record,
      RequirementFindings into) {
    String reportId = credential.id();
    LinkedHashSet<String> reasons = new LinkedHashSet<>();
    DecisionSteps.addTrust(reasons, TrustPolicies.authorizeDefinition(policy, credential, record));
    RecordCheck check = definitions.checkRecord(record, context);
    switch (check) {
      case RecordCheck.Excluded e -> DecisionSteps.addViolations(reasons, e.problems());
      case RecordCheck.Unsupported u -> reasons.add(DecisionSteps.UNSUPPORTED_DEFINITION);
      case RecordCheck.Consistent c -> {
        // no problem
      }
    }
    DecisionSteps.addTrust(
        reasons, TrustPolicies.checkAdmission(constraints, credential, record, evaluatedAt));
    if (!reasons.isEmpty()) {
      into.excluded().add(new ExcludedTraceEntry(reportId, record.id(), List.copyOf(reasons)));
      return;
    }

    Object value = DecisionSteps.decisiveValue(record);
    if (value instanceof DecisionSteps.NonDecisive n) {
      into.nonDecisive().add(n);
      into.excluded().add(new ExcludedTraceEntry(reportId, record.id(), List.of(n.name())));
      return;
    }
    DecisionSteps.Comparison comparison =
        DecisionSteps.compare((TypedValue) value, requirement.condition());
    PredicateResult predicate = comparison.predicate();
    if (predicate == null) {
      into.excluded().add(new ExcludedTraceEntry(reportId, record.id(), comparison.reasons()));
    } else {
      into.accepted().add(new AcceptedTraceEntry(reportId, record.id(), predicate));
    }
  }
}
