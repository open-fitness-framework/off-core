package org.openfitnessframework.off.core.model;

import static org.assertj.core.api.Assertions.assertThat;

import java.lang.reflect.Field;
import java.lang.reflect.Modifier;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.function.Supplier;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.json.JsonValue;

/** Quality constraints of the PROJ-15 model types (AC-8, AC-41). */
class Proj15ConstraintsTest {

  private static final List<Class<?>> RECORDS =
      List.of(
          FitnessProfile.class,
          Purpose.class,
          Requirement.class,
          Statement.class,
          Condition.class,
          EvidenceConstraints.class,
          AssertionDefinition.class,
          ValueRange.class,
          TrustPolicy.class,
          TrustedIssuer.class,
          TrustedKey.class,
          PublicKeyJwk.class,
          EvaluationRequest.class,
          FitnessDecision.class,
          Evaluator.class,
          DecisionError.class,
          RequirementResult.class,
          AcceptedTraceEntry.class,
          ExcludedTraceEntry.class);

  private static final String INTERNAL = "org.openfitnessframework.off.core.model.internal.";

  /** Documents with several violations each. */
  private static List<Supplier<Validation<?>>> broken() {
    JsonValue profile = Fixtures.with(Fixtures.a1(), "/name", "\"\"");
    profile = Fixtures.with(profile, "/requirements/0/condition/operator", "\"lt\"");
    JsonValue definition =
        Fixtures.with(AssertionDefinitionTest.measurement(), "/parameterSchema/type", "\"strng\"");
    definition = Fixtures.without(definition, "/unit");
    JsonValue policy = Fixtures.with(Fixtures.a3Original(), "/version", "\"\"");
    JsonValue request = Fixtures.with(Fixtures.a4(), "/coverage", "{}");
    request = Fixtures.with(request, "/purpose", "\"p\"");
    JsonValue decision = Fixtures.with(Fixtures.a5(), "/result", "null");
    decision = Fixtures.with(decision, "/requirementResults/0/reasons/0", "\"x\"");
    JsonValue p = profile;
    JsonValue d = definition;
    JsonValue t = policy;
    JsonValue q = request;
    JsonValue f = decision;
    return List.of(
        () -> FitnessProfile.read(p),
        () -> AssertionDefinition.read(d),
        () -> TrustPolicy.read(t),
        () -> EvaluationRequest.read(q),
        () -> FitnessDecision.read(f));
  }

  @Test
  @DisplayName(
      "§5–§11 AC-41: model types are records; readers and writers have no static mutable state")
  void immutable() throws ClassNotFoundException {
    for (Class<?> type : RECORDS) {
      assertThat(type.isRecord()).as(type.getSimpleName()).isTrue();
    }
    List<Class<?>> all = new ArrayList<>(RECORDS);
    for (String name :
        List.of(
            "ProfileReader",
            "DefinitionReader",
            "PolicyReader",
            "DecisionReader",
            "ArtifactWriter",
            "SchemaCheck",
            "ReportReader")) {
      all.add(Class.forName(INTERNAL + name));
    }
    for (Class<?> type : all) {
      for (Field field : type.getDeclaredFields()) {
        if (Modifier.isStatic(field.getModifiers())) {
          assertThat(Modifier.isFinal(field.getModifiers()))
              .as(type.getSimpleName() + "." + field.getName())
              .isTrue();
        }
      }
    }
  }

  @Test
  @DisplayName("§5–§11 AC-41: collections in the models are unmodifiable")
  void unmodifiable() {
    FitnessProfile p = FitnessProfile.read(Fixtures.a1()).value();
    assertThat(p.requirements()).isUnmodifiable();
    TrustPolicy t = TrustPolicy.read(Fixtures.a3()).value();
    assertThat(t.trustedIssuers()).isUnmodifiable();
    assertThat(t.trustedIssuers().get(0).keys()).isUnmodifiable();
    AssertionDefinition d = AssertionDefinition.read(AssertionDefinitionTest.measurement()).value();
    assertThat(d.requiredDetails()).isUnmodifiable();
    assertThat(d.indeterminateCases()).isUnmodifiable();
    FitnessDecision f = FitnessDecision.read(Fixtures.a5()).value();
    assertThat(f.requirementResults().get(0).reasons()).isUnmodifiable();
    assertThat(f.limitations()).isUnmodifiable();
  }

  @Test
  @DisplayName("§5–§11 AC-8 AC-41: identical input gives identical violations, also concurrently")
  void deterministic() throws Exception {
    List<Supplier<Validation<?>>> checks = broken();
    List<Validation<?>> reference = new ArrayList<>();
    for (Supplier<Validation<?>> check : checks) {
      Validation<?> r = check.get();
      assertThat(r.violations()).hasSizeGreaterThanOrEqualTo(2);
      reference.add(r);
    }
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<Validation<?>>> futures = new ArrayList<>();
      for (int i = 0; i < 16; i++) {
        for (Supplier<Validation<?>> check : checks) {
          futures.add(pool.submit(check::get));
        }
      }
      for (int i = 0; i < futures.size(); i++) {
        assertThat(futures.get(i).get()).isEqualTo(reference.get(i % checks.size()));
      }
    } finally {
      pool.shutdownNow();
    }
    Locale locale = Locale.getDefault();
    try {
      Locale.setDefault(Locale.GERMANY);
      for (int i = 0; i < checks.size(); i++) {
        assertThat(checks.get(i).get()).isEqualTo(reference.get(i));
      }
    } finally {
      Locale.setDefault(locale);
    }
  }
}
