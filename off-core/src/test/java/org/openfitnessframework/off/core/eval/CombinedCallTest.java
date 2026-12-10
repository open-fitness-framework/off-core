package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.lang.reflect.ParameterizedType;
import java.lang.reflect.Type;
import java.lang.reflect.WildcardType;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Deque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.Violation;
import org.openfitnessframework.off.core.definition.DefinitionEntry;
import org.openfitnessframework.off.core.definition.DefinitionPlugin;
import org.openfitnessframework.off.core.definition.ReportContext;
import org.openfitnessframework.off.core.jose.VerifiedReport;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.AssertionDefinition;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessReportCredential;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;

/** PROJ-18: report summary, the combined call and unchanged plug-in input (AC-1 – AC-9). */
class CombinedCallTest {

  private static final String A = "https://validator.example/reports/a.jwt";
  private static final String RA = "https://validator.example/reports/ra";

  /** A resolver that counts its lookups per {@code ArtifactRef}. */
  private static final class CountingResolver implements ArtifactResolver {
    private final ArtifactResolver delegate;
    private final Map<ArtifactRef, Integer> counts = Collections.synchronizedMap(new HashMap<>());

    CountingResolver(ArtifactResolver delegate) {
      this.delegate = delegate;
    }

    @Override
    public Lookup lookup(ArtifactRef ref) {
      counts.merge(ref, 1, Integer::sum);
      return delegate.lookup(ref);
    }
  }

  private static Evaluator evaluator(Case c, ArtifactResolver resolver) {
    return Evaluator.create(resolver, Set.of(c.policyRef()), c.definitions, c.limits, IDENTITY);
  }

  private static ArtifactRef putRequest(Case c) {
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    return pin(REQUEST_ID, request);
  }

  private static EvaluationResult combined(Case c) {
    ArtifactRef ref = putRequest(c);
    return DecisionFixtures.evaluator(c).evaluateWithInventory(ref, DECISION_ID, DECIDED_AT);
  }

  @Test
  @DisplayName(
      "AC-4 / AC-3: the combined call gives the decision of evaluate (JCS) and the inventory of"
          + " prepare, for every kind of entry")
  void combinedEqualsEvaluateAndPrepare() {
    Case c = DeterminismTest.mixed();
    ArtifactRef ref = putRequest(c);
    Evaluator evaluator = DecisionFixtures.evaluator(c);
    EvaluationResult result = evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT);
    FitnessDecision decision = evaluator.evaluate(ref, DECISION_ID, DECIDED_AT);

    assertThat(bytes(result.decision())).isEqualTo(bytes(decision));
    assertThat(result.decision().evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    List<InventoryEntry> inventory = result.inventory().orElseThrow();
    assertThat(inventory).isEqualTo(c.prepared().inventory());
    assertThat(inventory).hasSize(7);
    assertThat(inventory)
        .hasAtLeastOneElementOfType(InventoryEntry.Applicable.class)
        .hasAtLeastOneElementOfType(InventoryEntry.Duplicate.class)
        .hasAtLeastOneElementOfType(InventoryEntry.Quarantined.class)
        .hasAtLeastOneElementOfType(InventoryEntry.Excluded.class);
  }

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName(
      "AC-1: applicable, step-3 excluded and quarantined entries carry exactly id and issuer;"
          + " a step-2 exclusion has no summary")
  void summaries() {
    ReportSummary expected = new ReportSummary(RA, "https://validator.example/issuer");

    Case applicable = new Case();
    applicable.report(A, sign(with(a2(), "/id", "\"" + RA + "\"")));
    assertThat(((InventoryEntry.Applicable) applicable.only()).report()).isEqualTo(expected);

    Case scope = new Case().request(r -> with(r, "/subject/snapshotId", "\"https://x.example\""));
    scope.report(A, sign(with(a2(), "/id", "\"" + RA + "\"")));
    InventoryEntry.Excluded excluded = (InventoryEntry.Excluded) scope.only();
    assertThat(excluded.authenticated()).contains(expected);

    Case unsigned = new Case();
    unsigned.report(A, sign(jcs(a2()), KID, 2));
    InventoryEntry.Excluded failed = (InventoryEntry.Excluded) unsigned.only();
    assertThat(failed.report()).isNull();
    assertThat(failed.authenticated()).isEmpty();

    assertThatThrownBy(() -> new ReportSummary(RA, null)).isInstanceOf(NullPointerException.class);
  }

  @Test
  @DisplayName(
      "AC-2: no type reachable from PreparationResult, PreparedEvaluation, InventoryEntry or"
          + " EvaluationResult exposes payload bytes, VerifiedReport, credential or record")
  void noReportReachable() {
    Set<Class<?>> forbidden =
        Set.of(
            VerifiedReport.class,
            FitnessReportCredential.class,
            AssertionRecord.class,
            byte[].class);
    Deque<Class<?>> todo =
        new ArrayDeque<>(
            List.of(
                PreparationResult.class,
                PreparedEvaluation.class,
                InventoryEntry.class,
                EvaluationResult.class));
    Set<Class<?>> seen = new HashSet<>();
    List<String> reached = new ArrayList<>();
    while (!todo.isEmpty()) {
      Class<?> type = todo.pop();
      if (!seen.add(type)) {
        continue;
      }
      List<Class<?>> next = new ArrayList<>();
      if (type.isSealed()) {
        next.addAll(List.of(type.getPermittedSubclasses()));
      }
      for (Method m : type.getMethods()) {
        if (Modifier.isPublic(m.getModifiers())) {
          collect(m.getGenericReturnType(), next);
        }
      }
      for (Class<?> n : next) {
        if (forbidden.contains(n)) {
          reached.add(type.getSimpleName() + " → " + n.getSimpleName());
        }
        if (n.getPackageName().startsWith("org.openfitnessframework")) {
          todo.push(n);
        }
      }
    }
    assertThat(reached).isEmpty();
    assertThat(seen).contains(ReportSummary.class, InventoryEntry.Quarantined.class);
  }

  private static void collect(Type type, List<Class<?>> into) {
    switch (type) {
      case Class<?> c -> into.add(c.isArray() && c != byte[].class ? c.getComponentType() : c);
      case ParameterizedType p -> {
        collect(p.getRawType(), into);
        for (Type arg : p.getActualTypeArguments()) {
          collect(arg, into);
        }
      }
      case WildcardType w -> {
        for (Type bound : w.getUpperBounds()) {
          collect(bound, into);
        }
      }
      default -> {
        // type variables carry nothing of the report
      }
    }
  }

  @Test
  @DisplayName(
      "AC-5 / EC-9: an error decision has no inventory, distinct from the empty inventory of an"
          + " empty reportResources (EC-10)")
  void errorHasNoInventory() {
    Case limit = decisionCase();
    limit.report(A, sign(report()));
    limit.limits = EvaluationLimits.DEFAULTS.withMaxTotalResolvedBytes(100);
    EvaluationResult error = combined(limit);
    assertThat(error.decision().evaluationStatus()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(error.decision().errors().getFirst().code()).isEqualTo("RESOURCE_LIMIT");
    assertThat(error.inventory()).isEmpty();
    assertThat(error.toString()).contains("inventory=none");

    EvaluationResult empty = combined(decisionCase());
    assertThat(empty.decision().evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(empty.inventory()).contains(List.of());
    assertThat(empty.toString()).contains("0 entries");
  }

  @Test
  @DisplayName("AC-5: request not found, digest mismatch or invalid request → error, no inventory")
  void requestErrorsHaveNoInventory() {
    Case c = decisionCase();
    Evaluator evaluator = DecisionFixtures.evaluator(c);
    ArtifactRef missing = pin(REQUEST_ID, new byte[] {1});
    EvaluationResult notFound = evaluator.evaluateWithInventory(missing, DECISION_ID, DECIDED_AT);
    assertThat(notFound.inventory()).isEmpty();
    assertThat(bytes(notFound.decision()))
        .isEqualTo(bytes(evaluator.evaluate(missing, DECISION_ID, DECIDED_AT)));

    Case invalid = decisionCase();
    byte[] request = "{}".getBytes(java.nio.charset.StandardCharsets.UTF_8);
    invalid.add(REQUEST_ID, request);
    EvaluationResult bad =
        DecisionFixtures.evaluator(invalid)
            .evaluateWithInventory(pin(REQUEST_ID, request), DECISION_ID, DECIDED_AT);
    assertThat(bad.decision().errors().getFirst().code()).isEqualTo("INVALID_REQUEST");
    assertThat(bad.inventory()).isEmpty();
  }

  @Test
  @DisplayName(
      "AC-6 / EC-2: one combined call resolves request, profile, policy and every distinct report"
          + " exactly once")
  void resolvedOnce() {
    Case c = DeterminismTest.mixed();
    c.reference(c.reports.getFirst()); // the same ArtifactRef twice (EC-2)
    ArtifactRef request = putRequest(c);
    CountingResolver counting = new CountingResolver(c.resolver());
    EvaluationResult result =
        evaluator(c, counting).evaluateWithInventory(request, DECISION_ID, DECIDED_AT);
    assertThat(result.inventory().orElseThrow()).hasSize(8);
    assertThat(result.inventory().orElseThrow().getLast())
        .isInstanceOf(InventoryEntry.Duplicate.class)
        .extracting(InventoryEntry::ref)
        .isEqualTo(c.reports.getFirst());

    Set<ArtifactRef> expected = new HashSet<>(c.reports);
    expected.add(request);
    expected.add(c.profileRef());
    expected.add(c.policyRef());
    assertThat(counting.counts.keySet()).isEqualTo(expected);
    assertThat(counting.counts.values()).allMatch(n -> n == 1);
  }

  @Test
  @DisplayName("AC-7: the combined call checks its arguments like evaluate")
  @SuppressWarnings("NullAway")
  void argumentChecks() {
    Case c = decisionCase();
    ArtifactRef ref = putRequest(c);
    Evaluator evaluator = DecisionFixtures.evaluator(c);
    assertThatThrownBy(() -> evaluator.evaluateWithInventory(ref, "relative", DECIDED_AT))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT.plusMillis(5)))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> evaluator.evaluateWithInventory(ref, DECISION_ID, EVALUATED_AT.minusSeconds(1)))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("precedes");
    assertThatThrownBy(() -> evaluator.evaluateWithInventory(null, DECISION_ID, DECIDED_AT))
        .isInstanceOf(NullPointerException.class);
    ArtifactResolver failing =
        r -> {
          throw new OffException("disk failed", new java.io.IOException("x"));
        };
    Evaluator broken = evaluator(c, failing);
    assertThatThrownBy(() -> broken.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT))
        .isInstanceOf(OffException.class);
    assertThatThrownBy(() -> broken.evaluate(ref, DECISION_ID, DECIDED_AT))
        .isInstanceOf(OffException.class);
  }

  @Test
  @DisplayName(
      "AC-9 / EC-8: the plug-in receives the record FitnessReportCredential.read gives, with"
          + " parameters and details, and ReportContext.of the report")
  void pluginSeesSameRecord() {
    List<AssertionRecord> records = new ArrayList<>();
    List<ReportContext> contexts = new ArrayList<>();
    Case c = decisionCase();
    c.definitions =
        supported(
            DefinitionEntry.withPlugin(
                conformityRef(), jcs(conformity()), recording(conformityRef(), records, contexts)),
            completenessEntry(recording(completenessRef(), records, contexts)));
    byte[] withDetails = jcs(report("https://validator.example/reports/rc"));
    JsonValue emptyDetails = with(report(RA), TEST + "/details", "{}");
    c.report(A, sign(withDetails, KID, 1));
    c.report("https://validator.example/reports/e.jwt", sign(emptyDetails));

    FitnessDecision decision = combined(c).decision();
    assertThat(decision.result()).isEqualTo(DecisionResult.FIT);
    assertThat(records).hasSize(4);

    FitnessReportCredential read = FitnessReportCredential.read(withDetails).value();
    for (AssertionRecord expected : read.offReport().assertions()) {
      assertThat(records).contains(expected);
    }
    AssertionRecord measured = read.offReport().assertions().get(1);
    assertThat(measured.details()).isInstanceOf(JsonObject.class);
    assertThat(contexts).contains(ReportContext.of(read.offReport()));
    FitnessReportCredential readEmpty = FitnessReportCredential.read(jcs(emptyDetails)).value();
    assertThat(records).contains(readEmpty.offReport().assertions().getFirst());

    // EC-8: absent details → null, "details": {} → an empty object
    assertThat(records)
        .anyMatch(r ->
            r.kind() == read.offReport().assertions().getFirst().kind() && r.details() == null);
    assertThat(records).anyMatch(r -> r.details() != null && r.details().members().isEmpty());
  }

  private static DefinitionPlugin recording(
      ArtifactRef ref, List<AssertionRecord> records, List<ReportContext> contexts) {
    return new DefinitionPlugin() {
      @Override
      public ArtifactRef definition() {
        return ref;
      }

      @Override
      public List<Violation> checkRecord(
          AssertionRecord record, AssertionDefinition definition, ReportContext context) {
        records.add(record);
        contexts.add(context);
        return List.of();
      }
    };
  }

  @Test
  @DisplayName("EC-12: concurrent combined calls on one evaluator give equal results")
  void concurrent() throws Exception {
    Case c = DeterminismTest.mixed();
    ArtifactRef ref = putRequest(c);
    Evaluator evaluator = DecisionFixtures.evaluator(c);
    EvaluationResult first = evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT);
    ExecutorService pool = Executors.newFixedThreadPool(4);
    try {
      List<Future<EvaluationResult>> futures = new ArrayList<>();
      for (int i = 0; i < 8; i++) {
        futures.add(
            pool.submit(() -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT)));
      }
      for (Future<EvaluationResult> f : futures) {
        EvaluationResult r = f.get();
        assertThat(r).isEqualTo(first).hasSameHashCodeAs(first);
      }
    } finally {
      pool.shutdown();
    }
  }

  @Test
  @DisplayName("EvaluationResult: completed needs a completed decision, error an error decision")
  void resultFactories() {
    FitnessDecision completed = combined(decisionCase()).decision();
    Case limit = decisionCase();
    limit.limits = EvaluationLimits.DEFAULTS.withMaxTotalResolvedBytes(10);
    FitnessDecision error = combined(limit).decision();
    assertThatThrownBy(() -> EvaluationResult.completed(error, List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(() -> EvaluationResult.error(completed))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(EvaluationResult.error(error)).isEqualTo(EvaluationResult.error(error));
    assertThat(EvaluationResult.error(error))
        .isNotEqualTo(EvaluationResult.completed(completed, List.of()))
        .isNotEqualTo("x");
  }
}
