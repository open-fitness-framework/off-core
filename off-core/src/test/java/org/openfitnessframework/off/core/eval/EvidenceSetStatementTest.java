package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.io.ByteArrayInputStream;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Random;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.junit.jupiter.params.provider.ValueSource;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.EvaluationStatus;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;

/** PROJ-19: the caller-stated evidence set (AC-1 – AC-8, AC-10, EC-1 – EC-9). */
class EvidenceSetStatementTest {

  private static final String STATEMENT =
      "Discovered evidence set: OFF Catalogue https://catalogue.example searched for asset"
          + " urn:example:asset-1 at 2026-12-10T12:00:00Z; 3 reports found.";

  /** One evaluation set-up: an evaluator and the pinned request. */
  record Setup(Evaluator evaluator, ArtifactRef ref) {

    FitnessDecision without() {
      return evaluator.evaluate(ref, DECISION_ID, DECIDED_AT);
    }

    FitnessDecision with(String statement) {
      return evaluator.evaluate(ref, DECISION_ID, DECIDED_AT, statement);
    }

    EvaluationResult combinedWithout() {
      return evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT);
    }

    EvaluationResult combinedWith(String statement) {
      return evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT, statement);
    }
  }

  /** A named kind of decision (AC-2, AC-3). */
  record Kind(String name, Supplier<Setup> setup) {
    @Override
    public String toString() {
      return name;
    }
  }

  /** Puts the request of a case into its resolver. */
  private static Setup put(Case c) {
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    return new Setup(evaluator(c), pin(REQUEST_ID, request));
  }

  private static Case withReport() {
    Case c = decisionCase();
    c.report("https://validator.example/reports/a.jwt", sign(report()));
    return c;
  }

  // ---------------------------------------------------------------- kinds of decisions

  static Setup fit() {
    return put(withReport());
  }

  static Setup notFit() {
    Case c = decisionCase();
    c.report(
        "https://validator.example/reports/f.jwt",
        sign(measured("https://validator.example/reports/rf", "0.5")));
    return put(c);
  }

  /**
   * NOT_ASSESSABLE with an unsatisfiable-constraint line, a duplicate line and the no-record line.
   */
  static Setup withAllLines() {
    return put(DeterminismTest.mixed());
  }

  /** NOT_ASSESSABLE: empty reportResources (EC-8). */
  static Setup notAssessable() {
    return put(decisionCase());
  }

  static Setup notFound() {
    Case c = withReport();
    return new Setup(evaluator(c), pin(REQUEST_ID, c.requestBytes()));
  }

  static Setup digestMismatch() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    ArtifactResolver delegate = c.resolver();
    byte[] other = Arrays.copyOf(request, request.length + 1);
    other[request.length] = ' ';
    ArtifactResolver resolver =
        r ->
            r.id().equals(REQUEST_ID)
                ? ArtifactResolver.Lookup.found(new ByteArrayInputStream(other))
                : delegate.lookup(r);
    return new Setup(
        Evaluator.create(resolver, Set.of(c.policyRef()), c.definitions, c.limits, IDENTITY),
        pin(REQUEST_ID, request));
  }

  static Setup overArtifactLimit() {
    Case c = withReport();
    byte[] request = c.requestBytes();
    c.add(REQUEST_ID, request);
    c.limits = EvaluationLimits.DEFAULTS.withMaxArtifactBytes(request.length - 1);
    return new Setup(evaluator(c), pin(REQUEST_ID, request));
  }

  /** An evaluation error of steps 1–5: more than 10,000 reportResources. */
  static Setup tooManyReports() {
    Case c = decisionCase();
    ArtifactRef missing = pin("https://validator.example/reports/missing.jwt", new byte[] {1});
    for (int i = 0; i <= 10_000; i++) {
      c.reference(missing);
    }
    return put(c);
  }

  /** Evaluation errors of steps 1–5: profile and policy not found. */
  static Setup preparationErrors() {
    Case c = withReport();
    c.resolveProfile = false;
    c.resolvePolicy = false;
    return put(c);
  }

  /** An unreadable request: an evaluation error of step 1. */
  static Setup unreadableRequest() {
    Case c = withReport();
    byte[] request = "[]".getBytes(StandardCharsets.UTF_8);
    c.add(REQUEST_ID, request);
    return new Setup(evaluator(c), pin(REQUEST_ID, request));
  }

  static List<Kind> completedKinds() {
    return List.of(
        new Kind("FIT", EvidenceSetStatementTest::fit),
        new Kind("NOT_FIT", EvidenceSetStatementTest::notFit),
        new Kind(
            "NOT_ASSESSABLE with unsatisfiable, duplicate and no-record lines",
            EvidenceSetStatementTest::withAllLines),
        new Kind("NOT_ASSESSABLE, empty reportResources", EvidenceSetStatementTest::notAssessable));
  }

  static List<Kind> errorKinds() {
    return List.of(
        new Kind("request not found", EvidenceSetStatementTest::notFound),
        new Kind("request digest mismatch", EvidenceSetStatementTest::digestMismatch),
        new Kind("request over the artifact limit", EvidenceSetStatementTest::overArtifactLimit),
        new Kind("10,001 reportResources", EvidenceSetStatementTest::tooManyReports),
        new Kind("profile and policy not found", EvidenceSetStatementTest::preparationErrors),
        new Kind("unreadable request", EvidenceSetStatementTest::unreadableRequest));
  }

  static List<Kind> allKinds() {
    List<Kind> all = new ArrayList<>(completedKinds());
    all.addAll(errorKinds());
    return all;
  }

  /**
   * AC-2: the decisions are equal in every member except the first line of {@code limitations};
   * replacing that line in the decision with the statement gives the JCS bytes of the one without.
   */
  private static void assertOnlyFirstLineDiffers(
      FitnessDecision with, FitnessDecision without, String statement) {
    assertThat(with.limitations().getFirst()).isEqualTo(statement);
    assertThat(without.limitations().getFirst()).isEqualTo(SUBMITTED_ONLY);
    assertThat(with.limitations().subList(1, with.limitations().size()))
        .isEqualTo(without.limitations().subList(1, without.limitations().size()));
    assertThat(with.id()).isEqualTo(without.id());
    assertThat(with.request()).isEqualTo(without.request());
    assertThat(with.evaluator()).isEqualTo(without.evaluator());
    assertThat(with.decidedAt()).isEqualTo(without.decidedAt());
    assertThat(with.evaluationStatus()).isEqualTo(without.evaluationStatus());
    assertThat(with.result()).isEqualTo(without.result());
    assertThat(with.requirementResults()).isEqualTo(without.requirementResults());
    assertThat(with.errors()).isEqualTo(without.errors());
    List<String> restored = new ArrayList<>(with.limitations());
    restored.set(0, SUBMITTED_ONLY);
    assertThat(bytes(withLimitations(with, restored))).isEqualTo(bytes(without));
  }

  private static FitnessDecision withLimitations(FitnessDecision d, List<String> limitations) {
    return new FitnessDecision(
        d.id(),
        d.request(),
        d.evaluator(),
        d.decidedAt(),
        d.evaluationStatus(),
        d.result(),
        d.requirementResults(),
        d.errors(),
        limitations);
  }

  // ---------------------------------------------------------------- AC-1, AC-2, AC-3

  @ParameterizedTest(name = "{0}")
  @MethodSource("completedKinds")
  @DisplayName(
      "AC-1 / AC-2: a completed decision starts with the statement, then the revocation line and"
          + " the same lines; every other member is unchanged")
  void completedDecision(Kind kind) {
    Setup s = kind.setup().get();
    FitnessDecision without = s.without();
    FitnessDecision with = s.with(STATEMENT);
    assertThat(with.evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(with.limitations().get(1)).isEqualTo(NO_REVOCATION);
    assertOnlyFirstLineDiffers(with, without, STATEMENT);
  }

  @Test
  @DisplayName(
      "AC-2: FIT, NOT_FIT and NOT_ASSESSABLE are covered, and one decision has the unsatisfiable,"
          + " duplicate and no-record lines")
  void kindsCovered() {
    assertThat(fit().with(STATEMENT).result()).isEqualTo(DecisionResult.FIT);
    assertThat(notAssessable().with(STATEMENT).result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
    assertThat(notFit().with(STATEMENT).result()).isEqualTo(DecisionResult.NOT_FIT);
    FitnessDecision mixed = withAllLines().with(STATEMENT);
    assertThat(mixed.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
    assertThat(mixed.limitations()).hasSize(5);
    assertThat(mixed.limitations().get(2)).startsWith("Requirement width-completeness:");
    assertThat(mixed.limitations().get(3)).contains("is a duplicate of");
    assertThat(mixed.limitations().get(4))
        .isEqualTo("1 submitted report(s) contained no record for any requirement.");
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("errorKinds")
  @DisplayName(
      "AC-3 / AC-2: an error decision has exactly the statement and the revocation line; every"
          + " other member is unchanged")
  void errorDecision(Kind kind) {
    Setup s = kind.setup().get();
    FitnessDecision with = s.with(STATEMENT);
    assertThat(with.evaluationStatus()).isEqualTo(EvaluationStatus.ERROR);
    assertThat(with.limitations()).containsExactly(STATEMENT, NO_REVOCATION);
    assertOnlyFirstLineDiffers(with, s.without(), STATEMENT);
  }

  @Test
  @DisplayName("AC-3: the error codes of the error kinds")
  void errorCodes() {
    assertThat(codes(notFound().with(STATEMENT).errors())).isEqualTo("INVALID_REQUEST");
    assertThat(codes(digestMismatch().with(STATEMENT).errors())).isEqualTo("INVALID_REQUEST");
    assertThat(codes(overArtifactLimit().with(STATEMENT).errors())).isEqualTo("RESOURCE_LIMIT");
    assertThat(codes(tooManyReports().with(STATEMENT).errors())).isEqualTo("RESOURCE_LIMIT");
  }

  // ---------------------------------------------------------------- AC-4

  @Test
  @DisplayName(
      "AC-4: repeated evaluations and every order of reportResources give byte-identical"
          + " decisions with a statement")
  void deterministic() {
    Case base = DeterminismTest.mixed();
    Setup first = put(base);
    byte[] expected = bytes(first.with(STATEMENT));
    for (int i = 0; i < 3; i++) {
      assertThat(bytes(first.with(STATEMENT))).isEqualTo(expected);
    }
    String expectedText = withoutRequestDigest(first.with(STATEMENT));
    List<ArtifactRef> refs = new ArrayList<>(base.reports);
    List<List<ArtifactRef>> orders = new ArrayList<>();
    List<ArtifactRef> reversed = new ArrayList<>(refs);
    Collections.reverse(reversed);
    orders.add(reversed);
    Random random = new Random(19);
    for (int i = 0; i < 10; i++) {
      List<ArtifactRef> shuffled = new ArrayList<>(refs);
      Collections.shuffle(shuffled, random);
      orders.add(shuffled);
    }
    for (List<ArtifactRef> order : orders) {
      base.reports.clear();
      base.reports.addAll(order);
      Setup s = put(base);
      assertThat(withoutRequestDigest(s.with(STATEMENT)))
          .as(order.toString())
          .isEqualTo(expectedText);
      assertThat(withoutRequestDigest(s.combinedWith(STATEMENT).decision()))
          .isEqualTo(expectedText);
    }
  }

  private static String withoutRequestDigest(FitnessDecision d) {
    return text(d).replace(d.request().digest().value(), "<request digest>");
  }

  // ---------------------------------------------------------------- AC-5, AC-6

  @ParameterizedTest(name = "{0}")
  @MethodSource("completedKinds")
  @DisplayName(
      "AC-5: the combined call with a statement gives the decision of evaluate with it and the"
          + " inventory of the call without it")
  void combinedCompleted(Kind kind) {
    Setup s = kind.setup().get();
    EvaluationResult with = s.combinedWith(STATEMENT);
    assertThat(bytes(with.decision())).isEqualTo(bytes(s.with(STATEMENT)));
    assertThat(with.inventory()).isPresent();
    assertThat(with.inventory()).isEqualTo(s.combinedWithout().inventory());
    assertOnlyFirstLineDiffers(with.decision(), s.combinedWithout().decision(), STATEMENT);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("errorKinds")
  @DisplayName("AC-6: a combined call with a statement that ends in an error has no inventory")
  void combinedError(Kind kind) {
    Setup s = kind.setup().get();
    EvaluationResult with = s.combinedWith(STATEMENT);
    assertThat(with.inventory()).isEmpty();
    assertThat(with.decision().limitations()).containsExactly(STATEMENT, NO_REVOCATION);
    assertThat(bytes(with.decision())).isEqualTo(bytes(s.with(STATEMENT)));
  }

  // ---------------------------------------------------------------- AC-7

  /** Rule name in the message, offending character. */
  static Stream<Arguments> offending() {
    List<String[]> args = new ArrayList<>();
    String terminator = "must not contain a line terminator";
    String control = "must not contain a control character";
    String surrogate = "must not contain a lone surrogate";
    for (char c : new char[] {'\n', '\r', '\u0085', '\u2028', '\u2029'}) {
      args.add(new String[] {terminator, String.valueOf(c)});
    }
    for (char c : new char[] {'\u0000', '\t', '\u000B', '\u000C', '\u001F', '\u007F', '\u009F'}) {
      args.add(new String[] {control, String.valueOf(c)});
    }
    args.add(new String[] {surrogate, "\uD800"});
    args.add(new String[] {surrogate, "\uDBFF"});
    args.add(new String[] {surrogate, "\uDC00"});
    args.add(new String[] {surrogate, "\uDFFF"});
    List<Arguments> positioned = new ArrayList<>();
    for (String[] a : args) {
      String rule = a[0];
      String bad = a[1];
      String hex = String.format(Locale.ROOT, "U+%04X", (int) bad.charAt(0));
      positioned.add(Arguments.of(rule, hex + " at the start", bad + "abc def", 0));
      positioned.add(Arguments.of(rule, hex + " in the middle", "abc" + bad + "def", 3));
      positioned.add(Arguments.of(rule, hex + " at the end", "abc def" + bad, 7));
    }
    // a lone surrogate after a valid pair, and a low surrogate right after another lone one
    positioned.add(Arguments.of(surrogate, "pair then lone", "a\uD83D\uDE00\uD800b", 3));
    positioned.add(Arguments.of(surrogate, "reversed pair", "a\uDE00\uD83Db", 1));
    // an earlier offending character wins
    positioned.add(Arguments.of(control, "tab before LF", "a\tb\nc", 1));
    return positioned.stream();
  }

  /** A resolver that fails the test if it is called. */
  private static final class Untouchable implements ArtifactResolver {
    final AtomicInteger calls = new AtomicInteger();

    @Override
    public Lookup lookup(ArtifactRef ref) {
      calls.incrementAndGet();
      return Lookup.missing("untouchable");
    }
  }

  private static Evaluator untouchable(Untouchable resolver) {
    Case c = withReport();
    return Evaluator.create(resolver, Set.of(c.policyRef()), c.definitions, c.limits, IDENTITY);
  }

  @ParameterizedTest(name = "{1}")
  @MethodSource("offending")
  @DisplayName(
      "AC-7 / EC-4 / EC-5: an offending character throws IllegalArgumentException naming the rule"
          + " and its index, before the resolver is called")
  void invalidCharacter(String rule, String label, String statement, int index) {
    Untouchable resolver = new Untouchable();
    Evaluator evaluator = untouchable(resolver);
    ArtifactRef ref = pin(REQUEST_ID, new byte[] {1});
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, DECIDED_AT, statement))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(rule)
        .hasMessageContaining("at index " + index + ")");
    assertThatThrownBy(
            () -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT, statement))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining(rule)
        .hasMessageContaining("at index " + index + ")");
    assertThat(resolver.calls).hasValue(0);
  }

  @ParameterizedTest
  @ValueSource(
      strings = {
        " ",
        "   ",
        "\u00A0",
        " \u00A0 ",
        "\u1680",
        "\u2000\u2005\u200A",
        "\u202F",
        "\u205F",
        "\u3000",
        "\u3000 \u2003"
      })
  @DisplayName(
      "AC-7: a statement of only White_Space characters throws IllegalArgumentException without"
          + " an index, before the resolver is called")
  void whiteSpaceOnly(String statement) {
    Untouchable resolver = new Untouchable();
    Evaluator evaluator = untouchable(resolver);
    ArtifactRef ref = pin(REQUEST_ID, new byte[] {1});
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, DECIDED_AT, statement))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must contain a character that is not white space")
        .hasMessageNotContaining("index");
    assertThatThrownBy(
            () -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT, statement))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must contain a character that is not white space");
    assertThat(resolver.calls).hasValue(0);
  }

  @Test
  @DisplayName("AC-7: an empty statement throws IllegalArgumentException without an index")
  void empty() {
    Untouchable resolver = new Untouchable();
    Evaluator evaluator = untouchable(resolver);
    ArtifactRef ref = pin(REQUEST_ID, new byte[] {1});
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, DECIDED_AT, ""))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must not be empty")
        .hasMessageNotContaining("index");
    assertThatThrownBy(() -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT, ""))
        .isInstanceOf(IllegalArgumentException.class)
        .hasMessageContaining("must not be empty");
    assertThat(resolver.calls).hasValue(0);
  }

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName("AC-10: a null statement throws NullPointerException like the other arguments")
  void nullStatement() {
    Untouchable resolver = new Untouchable();
    Evaluator evaluator = untouchable(resolver);
    ArtifactRef ref = pin(REQUEST_ID, new byte[] {1});
    assertThatThrownBy(() -> evaluator.evaluate(ref, DECISION_ID, DECIDED_AT, null))
        .isInstanceOf(NullPointerException.class);
    assertThatThrownBy(() -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT, null))
        .isInstanceOf(NullPointerException.class);
    assertThat(resolver.calls).hasValue(0);
  }

  @Test
  @DisplayName(
      "EC-6: an invalid statement together with an invalid decisionId or decidedAt throws"
          + " IllegalArgumentException")
  void invalidStatementAndArguments() {
    Untouchable resolver = new Untouchable();
    Evaluator evaluator = untouchable(resolver);
    ArtifactRef ref = pin(REQUEST_ID, new byte[] {1});
    assertThatThrownBy(() -> evaluator.evaluate(ref, "relative", DECIDED_AT, "a\nb"))
        .isInstanceOf(IllegalArgumentException.class);
    assertThatThrownBy(
            () -> evaluator.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT.plusMillis(1), ""))
        .isInstanceOf(IllegalArgumentException.class);
    assertThat(resolver.calls).hasValue(0);
  }

  // ---------------------------------------------------------------- AC-8, EC-1 – EC-3

  static Stream<Arguments> validEdges() {
    return Stream.of(
        Arguments.of("leading and trailing spaces", "  searched the catalogue  "),
        Arguments.of("U+00A0 inside", "searched\u00A0the catalogue"),
        Arguments.of("letters outside ASCII", "Katalog durchsucht: Größe, Ærø, 日本語, Ελλάδα"),
        Arguments.of("surrogate pair", "searched \uD83D\uDD0D the catalogue \uD800\uDC00"),
        Arguments.of("100,000 characters", longStatement()),
        Arguments.of("one character", "x"),
        Arguments.of("non-white-space after white space", "\u3000x"));
  }

  private static String longStatement() {
    StringBuilder b = new StringBuilder();
    String unit = "catalogue ä \uD83D\uDD0D ";
    while (b.length() < 100_000) {
      b.append(unit);
    }
    b.setLength(100_000);
    if (Character.isHighSurrogate(b.charAt(99_999)) || b.charAt(99_999) == ' ') {
      b.setCharAt(99_999, 'z');
    }
    return b.toString();
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("validEdges")
  @DisplayName(
      "AC-8 / EC-3: valid edge statements are written exactly as given, as UTF-8 in the JCS"
          + " bytes")
  void validEdge(String label, String statement) {
    Setup s = fit();
    FitnessDecision with = s.with(statement);
    assertThat(with.limitations().getFirst()).isEqualTo(statement);
    byte[] jcs = bytes(with);
    assertThat(new String(jcs, StandardCharsets.UTF_8)).contains("[\"" + statement + "\",");
    assertThat(FitnessDecision.read(jcs).value()).isEqualTo(with);
    assertOnlyFirstLineDiffers(with, s.without(), statement);
    assertThat(s.combinedWith(statement).decision()).isEqualTo(with);
  }

  @Test
  @DisplayName("AC-8: the 100,000-character statement has that length")
  void longStatementLength() {
    assertThat(longStatement()).hasSize(100_000);
  }

  @Test
  @DisplayName("AC-8: a statement with quotes and backslashes reads back from JCS unchanged")
  void escapedCharacters() {
    String statement = "searched \"catalogue\" at C:\\off";
    FitnessDecision with = fit().with(statement);
    assertThat(FitnessDecision.read(bytes(with)).value().limitations().getFirst())
        .isEqualTo(statement);
  }

  @ParameterizedTest(name = "{0}")
  @MethodSource("allKinds")
  @DisplayName(
      "EC-1: the statement equal to the submitted-only line gives the decision without a"
          + " statement")
  void submittedOnlyStatement(Kind kind) {
    Setup s = kind.setup().get();
    assertThat(bytes(s.with(SUBMITTED_ONLY))).isEqualTo(bytes(s.without()));
  }

  @Test
  @DisplayName("EC-2: the statement equal to the revocation line appears twice")
  void revocationStatement() {
    assertThat(fit().with(NO_REVOCATION).limitations())
        .containsExactly(NO_REVOCATION, NO_REVOCATION);
    assertThat(notFound().with(NO_REVOCATION).limitations())
        .containsExactly(NO_REVOCATION, NO_REVOCATION);
  }

  @Test
  @DisplayName(
      "EC-8: empty reportResources with a statement give a completed NOT_ASSESSABLE decision"
          + " starting with the statement and the revocation line")
  void emptyReportResources() {
    FitnessDecision d = notAssessable().with(STATEMENT);
    assertThat(d.evaluationStatus()).isEqualTo(EvaluationStatus.COMPLETED);
    assertThat(d.result()).isEqualTo(DecisionResult.NOT_ASSESSABLE);
    assertThat(d.limitations()).startsWith(STATEMENT, NO_REVOCATION);
  }

  // ---------------------------------------------------------------- AC-10, EC-7, EC-9

  @Test
  @SuppressWarnings("NullAway")
  @DisplayName("AC-10 / EC-7: with a valid statement the other argument checks throw as before")
  void otherArgumentChecks() {
    Setup s = fit();
    Evaluator e = s.evaluator();
    ArtifactRef ref = s.ref();
    for (boolean combined : new boolean[] {false, true}) {
      Call call =
          combined
              ? (r, id, at) -> e.evaluateWithInventory(r, id, at, STATEMENT)
              : (r, id, at) -> e.evaluate(r, id, at, STATEMENT);
      assertThatThrownBy(() -> call.run(null, DECISION_ID, DECIDED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> call.run(ref, null, DECIDED_AT))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> call.run(ref, DECISION_ID, null))
          .isInstanceOf(NullPointerException.class);
      assertThatThrownBy(() -> call.run(ref, "decisions/1", DECIDED_AT))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> call.run(ref, DECISION_ID, DECIDED_AT.plusMillis(1)))
          .isInstanceOf(IllegalArgumentException.class);
      assertThatThrownBy(() -> call.run(ref, DECISION_ID, EVALUATED_AT.minusSeconds(1)))
          .isInstanceOf(IllegalArgumentException.class)
          .hasMessageContaining("evaluatedAt");
    }
    Case c = withReport();
    ArtifactResolver failing =
        r -> {
          throw new OffException("disk failed", new java.io.IOException("x"));
        };
    Evaluator broken =
        Evaluator.create(failing, Set.of(c.policyRef()), c.definitions, c.limits, IDENTITY);
    assertThatThrownBy(() -> broken.evaluate(ref, DECISION_ID, DECIDED_AT, STATEMENT))
        .isInstanceOf(OffException.class);
    assertThatThrownBy(() -> broken.evaluateWithInventory(ref, DECISION_ID, DECIDED_AT, STATEMENT))
        .isInstanceOf(OffException.class);
  }

  @FunctionalInterface
  private interface Call {
    Object run(ArtifactRef ref, String decisionId, Instant decidedAt);
  }

  @Test
  @DisplayName(
      "AC-10: the existing calls, EvaluationResult and the two constants keep their signatures"
          + " and values; the statement comes through overloads")
  void signatures() throws Exception {
    Method evaluate =
        Evaluator.class.getMethod("evaluate", ArtifactRef.class, String.class, Instant.class);
    assertThat(evaluate.getReturnType()).isEqualTo(FitnessDecision.class);
    Method combined =
        Evaluator.class.getMethod(
            "evaluateWithInventory", ArtifactRef.class, String.class, Instant.class);
    assertThat(combined.getReturnType()).isEqualTo(EvaluationResult.class);
    assertThat(
            Evaluator.class
                .getMethod("evaluate", ArtifactRef.class, String.class, Instant.class, String.class)
                .getReturnType())
        .isEqualTo(FitnessDecision.class);
    assertThat(
            Evaluator.class
                .getMethod(
                    "evaluateWithInventory",
                    ArtifactRef.class,
                    String.class,
                    Instant.class,
                    String.class)
                .getReturnType())
        .isEqualTo(EvaluationResult.class);
    assertThat(Evaluator.SUBMITTED_ONLY)
        .isEqualTo("Submitted-only evidence set; no discovery was performed.");
    assertThat(Evaluator.NO_REVOCATION).isEqualTo("No revocation channel was checked.");
    for (String name : List.of("SUBMITTED_ONLY", "NO_REVOCATION")) {
      int modifiers = Evaluator.class.getField(name).getModifiers();
      assertThat(Modifier.isPublic(modifiers) && Modifier.isStatic(modifiers)).isTrue();
      assertThat(Modifier.isFinal(modifiers)).isTrue();
    }
    List<String> members =
        Arrays.stream(EvaluationResult.class.getDeclaredMethods())
            .filter(m -> Modifier.isPublic(m.getModifiers()))
            .map(Method::getName)
            .sorted()
            .toList();
    assertThat(members)
        .containsExactly(
            "completed", "decision", "equals", "error", "hashCode", "inventory", "toString");
  }

  @Test
  @DisplayName(
      "EC-9: concurrent evaluations on one evaluator with different statements each carry their"
          + " own statement")
  void concurrent() throws Exception {
    Setup s = withAllLines();
    byte[] base = bytes(s.without());
    ExecutorService pool = Executors.newFixedThreadPool(8);
    try {
      List<Future<FitnessDecision>> futures = new ArrayList<>();
      for (int i = 0; i < 32; i++) {
        String statement = "statement " + i;
        boolean plain = i % 2 == 0;
        futures.add(
            pool.submit(() -> plain ? s.with(statement) : s.combinedWith(statement).decision()));
      }
      for (int i = 0; i < futures.size(); i++) {
        FitnessDecision d = futures.get(i).get();
        assertThat(d.limitations().getFirst()).isEqualTo("statement " + i);
        List<String> restored = new ArrayList<>(d.limitations());
        restored.set(0, SUBMITTED_ONLY);
        assertThat(bytes(withLimitations(d, restored))).isEqualTo(base);
      }
    } finally {
      pool.shutdownNow();
    }
  }
}
