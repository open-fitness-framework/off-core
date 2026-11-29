package org.openfitnessframework.off.core.eval;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.IdentityHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.canon.Jcs;
import org.openfitnessframework.off.core.definition.DefinitionReasonCodes;
import org.openfitnessframework.off.core.definition.RecordCheck;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.definition.SupportedDefinitions;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.model.AcceptedTraceEntry;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.Condition;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.ExcludedTraceEntry;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.model.PredicateResult;
import org.openfitnessframework.off.core.model.Requirement;
import org.openfitnessframework.off.core.model.RequirementOutcome;
import org.openfitnessframework.off.core.model.RequirementResult;
import org.openfitnessframework.off.core.model.ResultReason;
import org.openfitnessframework.off.core.model.TestResult;
import org.openfitnessframework.off.core.model.TrustPolicy;
import org.openfitnessframework.off.core.trust.EffectiveConstraints;
import org.openfitnessframework.off.core.trust.TrustCheck;
import org.openfitnessframework.off.core.trust.TrustPolicies;
import org.openfitnessframework.off.core.trust.TrustReason;
import org.openfitnessframework.off.core.trust.UnsatisfiableCause;
import org.openfitnessframework.off.core.value.TypedValue;
import org.openfitnessframework.off.core.value.TypedValues;
import org.openfitnessframework.off.core.value.Uris;
import org.openfitnessframework.off.core.value.ValueType;

/**
 * Steps 6–8 of the evaluation (OFF 0.3 §10.3–§10.5) and the decision (§11) over a prepared
 * evaluation. See {@link Evaluator} for the rules.
 */
final class DecisionSteps {

  static final String PARAMETERS_MISMATCH = "PARAMETERS_MISMATCH";
  static final String UNSUPPORTED_DEFINITION = "UNSUPPORTED_DEFINITION";
  static final String INVALID_VALUE = "INVALID_VALUE";
  static final String PREDICATE_SATISFIED = "PREDICATE_SATISFIED";
  static final String PREDICATE_VIOLATED = "PREDICATE_VIOLATED";
  static final String CONFLICTING_EVIDENCE = "CONFLICTING_EVIDENCE";
  static final String NO_ADMISSIBLE_EVIDENCE = "NO_ADMISSIBLE_EVIDENCE";

  /** The non-decisive reasons of admitted records (§10.3), in the order of AC-21. */
  enum NonDecisive {
    EXECUTION_ERROR,
    INCONCLUSIVE,
    INAPPLICABLE,
    NOT_EXECUTED
  }

  /** §11, AC-25: by report, then assertion (absent first), then the reasons as a tie-breaker. */
  static final Comparator<ExcludedTraceEntry> EXCLUDED_ORDER =
      Comparator.comparing(ExcludedTraceEntry::report)
          .thenComparing(
              ExcludedTraceEntry::assertion, Comparator.nullsFirst(Comparator.naturalOrder()))
          .thenComparing(e -> String.join(",", e.reasons()));

  /** §11, AC-25: by report, then assertion, then the predicate as a tie-breaker. */
  static final Comparator<AcceptedTraceEntry> ACCEPTED_ORDER =
      Comparator.comparing(AcceptedTraceEntry::report)
          .thenComparing(AcceptedTraceEntry::assertion)
          .thenComparing(a -> a.predicate().specName());

  private final PreparedEvaluation prepared;
  private final SupportedDefinitions definitions;
  private final TrustPolicy policy;
  private final Instant evaluatedAt;
  private final List<Requirement> requirements;
  private final List<InventoryEntry.Applicable> applicable = new ArrayList<>();
  private final List<PreExcluded> preExcluded = new ArrayList<>();

  /** The requirement ids per statement (definition and JCS parameters), for exact matching. */
  private final Map<StatementKey, Set<String>> statements = new HashMap<>();

  /** The definitions used by requirements. */
  private final Set<ArtifactRef> requiredDefinitions = new HashSet<>();

  /** The statement key of each record seen, computed once (records compare by identity). */
  private final IdentityHashMap<AssertionRecord, StatementKey> recordKeys = new IdentityHashMap<>();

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
   * A report excluded or quarantined in steps 2–5.
   *
   * @param ref the entry of {@code reportResources}
   * @param report the trace {@code report}, or {@code null} if no valid trace id exists
   * @param reasons the PROJ-9 reason codes in their order
   * @param definitions the definitions used by its records, or {@code null} if not authenticated
   */
  private record PreExcluded(
      ArtifactRef ref,
      @Nullable String report,
      List<String> reasons,
      @Nullable Set<ArtifactRef> definitions) {

    boolean affects(Requirement requirement) {
      return definitions == null || definitions.contains(requirement.statement().definition());
    }
  }

  private DecisionSteps(PreparedEvaluation prepared, SupportedDefinitions definitions) {
    this.prepared = prepared;
    this.definitions = definitions;
    this.policy = prepared.policy();
    this.evaluatedAt = prepared.request().evaluatedAt();
    this.requirements = prepared.profile().requirements();
    for (Requirement requirement : requirements) {
      statements.computeIfAbsent(key(requirement), k -> new HashSet<>()).add(requirement.id());
      requiredDefinitions.add(requirement.statement().definition());
    }
    for (InventoryEntry entry : prepared.inventory()) {
      switch (entry) {
        case InventoryEntry.Applicable a -> applicable.add(a);
        case InventoryEntry.Excluded e ->
            preExcluded.add(preExcluded(e.ref(), e.reasons(), e.report()));
        case InventoryEntry.Quarantined q ->
            preExcluded.add(preExcluded(q.ref(), q.reasons(), q.report()));
        case InventoryEntry.Duplicate d -> {
          // accounted for in limitations only (AC-11)
        }
      }
    }
  }

  /**
   * Runs steps 6–8 and builds the completed decision.
   *
   * @param header the members from the caller and the configuration
   * @param prepared the prepared evaluation
   * @param definitions the supported definitions
   * @return the decision
   */
  static FitnessDecision decide(
      Evaluator.Header header, PreparedEvaluation prepared, SupportedDefinitions definitions) {
    return new DecisionSteps(prepared, definitions).decision(header);
  }

  private FitnessDecision decision(Evaluator.Header header) {
    List<RequirementResult> results = new ArrayList<>();
    List<String> unsatisfiable = new ArrayList<>();
    for (Requirement requirement : requirements) {
      EffectiveConstraints constraints = TrustPolicies.effectiveConstraints(policy, requirement);
      if (constraints.isUnsatisfiable()) {
        unsatisfiable.add(
            "Requirement "
                + requirement.id()
                + ": "
                + String.join(
                    "; ",
                    constraints.unsatisfiableCauses().stream()
                        .map(UnsatisfiableCause::message)
                        .toList())
                + "; no evidence can be admitted.");
      }
      results.add(evaluate(requirement, constraints));
    }
    return new FitnessDecision(
        header.id(),
        header.request(),
        header.evaluator(),
        header.decidedAt(),
        EvaluationStatus.COMPLETED,
        aggregate(results),
        results,
        List.of(),
        limitations(unsatisfiable));
  }

  // ---------------------------------------------------------------- step 6: matching

  private RequirementResult evaluate(Requirement requirement, EffectiveConstraints constraints) {
    List<AcceptedTraceEntry> accepted = new ArrayList<>();
    List<ExcludedTraceEntry> excluded = new ArrayList<>();
    Set<NonDecisive> nonDecisive = EnumSet.noneOf(NonDecisive.class);
    boolean supported = definitions.isSupported(requirement.statement().definition());

    for (PreExcluded pre : preExcluded) {
      if (pre.report() != null && pre.affects(requirement)) {
        excluded.add(new ExcludedTraceEntry(pre.report(), null, pre.reasons()));
      }
    }

    for (InventoryEntry.Applicable entry : applicable) {
      VerifiedReport report = entry.report();
      FitnessReportCredential credential = report.credential();
      for (AssertionRecord record : credential.offReport().assertions()) {
        if (!record.definition().equals(requirement.statement().definition())) {
          continue;
        }
        if (!key(record).matches(key(requirement))) {
          if (!matchesOther(record, requirement)) {
            excluded.add(
                new ExcludedTraceEntry(credential.id(), record.id(), List.of(PARAMETERS_MISMATCH)));
          }
          continue;
        }
        if (!supported) {
          excluded.add(
              new ExcludedTraceEntry(
                  credential.id(), record.id(), List.of(UNSUPPORTED_DEFINITION)));
          continue;
        }
        admit(requirement, constraints, report, record, accepted, excluded, nonDecisive);
      }
    }

    accepted.sort(ACCEPTED_ORDER);
    excluded.sort(EXCLUDED_ORDER);
    RequirementOutcome outcome;
    List<String> reasons;
    if (!supported) {
      outcome = RequirementOutcome.UNKNOWN;
      reasons = List.of(UNSUPPORTED_DEFINITION);
    } else {
      boolean pass = accepted.stream().anyMatch(a -> a.predicate() == PredicateResult.PASS);
      boolean fail = accepted.stream().anyMatch(a -> a.predicate() == PredicateResult.FAIL);
      if (pass && fail) {
        outcome = RequirementOutcome.CONFLICT;
        reasons = List.of(CONFLICTING_EVIDENCE);
      } else if (pass) {
        outcome = RequirementOutcome.PASS;
        reasons = List.of(PREDICATE_SATISFIED);
      } else if (fail) {
        outcome = RequirementOutcome.FAIL;
        reasons = List.of(PREDICATE_VIOLATED);
      } else {
        outcome = RequirementOutcome.UNKNOWN;
        List<String> unknown = new ArrayList<>();
        unknown.add(NO_ADMISSIBLE_EVIDENCE);
        nonDecisive.forEach(n -> unknown.add(n.name()));
        reasons = unknown;
      }
    }
    return new RequirementResult(requirement.id(), outcome, reasons, accepted, excluded);
  }

  /** §10.3: the record exactly matches another requirement of the profile. */
  private boolean matchesOther(AssertionRecord record, Requirement self) {
    StatementKey key = key(record);
    if (key.parameters() == null) {
      return false;
    }
    Set<String> ids = statements.getOrDefault(key, Set.of());
    return ids.size() > (ids.contains(self.id()) ? 1 : 0);
  }

  private StatementKey key(AssertionRecord record) {
    return recordKeys.computeIfAbsent(record, r -> StatementKey.of(r.definition(), r.parameters()));
  }

  private static StatementKey key(Requirement requirement) {
    return StatementKey.of(
        requirement.statement().definition(), requirement.statement().parameters());
  }

  // ---------------------------------------------------------------- step 7: admission

  private void admit(
      Requirement requirement,
      EffectiveConstraints constraints,
      VerifiedReport report,
      AssertionRecord record,
      List<AcceptedTraceEntry> accepted,
      List<ExcludedTraceEntry> excluded,
      Set<NonDecisive> nonDecisive) {
    FitnessReportCredential credential = report.credential();
    String reportId = credential.id();
    LinkedHashSet<String> reasons = new LinkedHashSet<>();
    addTrust(reasons, TrustPolicies.authorizeDefinition(policy, credential, record));
    RecordCheck check = definitions.checkRecord(record, ReportContext.of(credential.offReport()));
    switch (check) {
      case RecordCheck.Excluded e -> addViolations(reasons, e.problems());
      case RecordCheck.Unsupported u -> reasons.add(UNSUPPORTED_DEFINITION);
      case RecordCheck.Consistent c -> {
        // no problem
      }
    }
    addTrust(reasons, TrustPolicies.checkAdmission(constraints, credential, record, evaluatedAt));
    if (!reasons.isEmpty()) {
      excluded.add(new ExcludedTraceEntry(reportId, record.id(), List.copyOf(reasons)));
      return;
    }

    Object value = decisiveValue(record);
    if (value instanceof NonDecisive n) {
      nonDecisive.add(n);
      excluded.add(new ExcludedTraceEntry(reportId, record.id(), List.of(n.name())));
      return;
    }
    Comparison comparison = compare((TypedValue) value, requirement.condition());
    PredicateResult predicate = comparison.predicate();
    if (predicate == null) {
      excluded.add(new ExcludedTraceEntry(reportId, record.id(), comparison.reasons()));
    } else {
      accepted.add(new AcceptedTraceEntry(reportId, record.id(), predicate));
    }
  }

  /**
   * The result of comparing a decisive value with a condition.
   *
   * @param predicate {@code PASS} or {@code FAIL}, or {@code null} if the comparison failed
   * @param reasons the exclusion reasons if the comparison failed, otherwise empty
   */
  record Comparison(@Nullable PredicateResult predicate, List<String> reasons) {}

  /**
   * §10.3, AC-17, AC-18: compares a decisive value with the condition exactly. A type or unit
   * mismatch (prevented by PROJ-7, so defensive) gives {@code INVALID_VALUE} or {@code
   * UNIT_MISMATCH}, never {@code FAIL}.
   */
  static Comparison compare(TypedValue value, Condition condition) {
    Validation<Boolean> result =
        TypedValues.compare(value, condition.operator(), condition.expected());
    if (!result.isValid()) {
      LinkedHashSet<String> reasons = new LinkedHashSet<>();
      addViolations(reasons, result.violations());
      return new Comparison(null, List.copyOf(reasons));
    }
    return new Comparison(result.value() ? PredicateResult.PASS : PredicateResult.FAIL, List.of());
  }

  /**
   * §5.2, §10.3: the comparison value of an admitted record, or why it is not decisive.
   *
   * @return a {@link TypedValue} or a {@link NonDecisive}
   */
  static Object decisiveValue(AssertionRecord record) {
    TestResult result = record.result();
    if (result != null) {
      return switch (result.outcome()) {
        case PASSED -> new TypedValue(ValueType.BOOLEAN, "true", null);
        case FAILED -> new TypedValue(ValueType.BOOLEAN, "false", null);
        case CANT_TELL ->
            result.reason() == ResultReason.EXECUTION_ERROR
                ? NonDecisive.EXECUTION_ERROR
                : NonDecisive.INCONCLUSIVE;
        case INAPPLICABLE -> NonDecisive.INAPPLICABLE;
        case UNTESTED -> NonDecisive.NOT_EXECUTED;
      };
    }
    TypedValue value = record.value();
    var status = record.executionStatus();
    if (status == null) {
      // a valid record always has a result or an execution status
      return NonDecisive.INCONCLUSIVE;
    }
    return switch (status) {
      case COMPLETED -> value == null ? NonDecisive.INCONCLUSIVE : value;
      case ERROR -> NonDecisive.EXECUTION_ERROR;
      case INCONCLUSIVE -> NonDecisive.INCONCLUSIVE;
      case NOT_EXECUTED -> NonDecisive.NOT_EXECUTED;
      case INAPPLICABLE -> NonDecisive.INAPPLICABLE;
    };
  }

  private static void addTrust(Set<String> reasons, TrustCheck check) {
    for (TrustReason reason : check.reasons()) {
      reasons.add(reason.code().specName());
    }
  }

  private static void addViolations(Set<String> reasons, List<Violation> violations) {
    for (Violation violation : violations) {
      reasons.add(DefinitionReasonCodes.forRecord(violation.code()).orElse(INVALID_VALUE));
    }
  }

  // ---------------------------------------------------------------- step 8: aggregation

  /** §10.5: the core conjunction rule. */
  static DecisionResult aggregate(List<RequirementResult> results) {
    boolean allPass = true;
    for (RequirementResult result : results) {
      if (result.outcome() == RequirementOutcome.FAIL) {
        return DecisionResult.NOT_FIT;
      }
      allPass &= result.outcome() == RequirementOutcome.PASS;
    }
    return allPass ? DecisionResult.FIT : DecisionResult.NOT_ASSESSABLE;
  }

  // ---------------------------------------------------------------- limitations

  private List<String> limitations(List<String> unsatisfiable) {
    List<String> lines = new ArrayList<>();
    lines.add(Evaluator.SUBMITTED_ONLY);
    lines.add(Evaluator.NO_REVOCATION);
    lines.addAll(unsatisfiable);

    List<String> duplicates = new ArrayList<>();
    for (InventoryEntry entry : prepared.inventory()) {
      if (entry instanceof InventoryEntry.Duplicate d) {
        duplicates.add(
            "Report "
                + d.ref().id()
                + " is a duplicate of "
                + d.primary().id()
                + " and was counted once.");
      }
    }
    duplicates.sort(Comparator.naturalOrder());
    lines.addAll(duplicates);

    int irrelevant = 0;
    for (InventoryEntry.Applicable entry : applicable) {
      if (!relevant(entry.report())) {
        irrelevant++;
      }
    }
    if (irrelevant > 0) {
      lines.add(irrelevant + " submitted report(s) contained no record for any requirement.");
    }

    List<String> unnamed = new ArrayList<>();
    for (PreExcluded pre : preExcluded) {
      if (pre.report() == null) {
        unnamed.add(
            "Report "
                + pre.ref().id()
                + " was excluded before matching ("
                + String.join(", ", pre.reasons())
                + ") and cannot be named in a trace.");
      }
    }
    unnamed.sort(Comparator.naturalOrder());
    lines.addAll(unnamed);
    return lines;
  }

  /** AC-12: a record of the report uses the definition of a requirement. */
  private boolean relevant(VerifiedReport report) {
    for (AssertionRecord record : report.credential().offReport().assertions()) {
      if (requiredDefinitions.contains(record.definition())) {
        return true;
      }
    }
    return false;
  }

  // ---------------------------------------------------------------- reports excluded early

  private static PreExcluded preExcluded(
      ArtifactRef ref, List<ReportReason> reasons, @Nullable VerifiedReport report) {
    List<String> codes = reasons.stream().map(r -> r.code().specName()).toList();
    if (report == null) {
      return new PreExcluded(ref, traceId(ref.id()), codes, null);
    }
    Set<ArtifactRef> used = new LinkedHashSet<>();
    for (AssertionRecord record : report.credential().offReport().assertions()) {
      used.add(record.definition());
    }
    return new PreExcluded(ref, report.credential().id(), codes, used);
  }

  /** §11: a trace {@code report} is an HTTPS URI without fragment (PROJ-15). */
  static @Nullable String traceId(String id) {
    return Uris.checkHttps(id, "").isValid() && id.indexOf('#') < 0 ? id : null;
  }
}
