package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TimeZone;
import java.util.stream.Stream;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.model.ArtifactRef;

/** Inventory, total limit and determinism (§10.1, §10.2, §11; AC-26 – AC-30). */
class InventoryTest {

  static final Path EVAL = Path.of("src/main/java/org/openfitnessframework/off/core/eval");

  static final String A = "https://validator.example/reports/a.jwt";
  static final String B = "https://validator.example/reports/b.jwt";
  static final String C = "https://validator.example/reports/c.jwt";
  static final String D = "https://validator.example/reports/d.jwt";
  static final String E = "https://validator.example/reports/e.jwt";
  static final String F = "https://validator.example/reports/f.jwt";

  /** Reports covering every state: applicable, excluded, duplicate, quarantined. */
  static final class Mixed {
    final Case base = new Case();
    final List<ArtifactRef> refs = new ArrayList<>();
    final Map<String, byte[]> bytes = new HashMap<>();

    Mixed() {
      put(A, sign(a2()));
      put(B, signSpaced(a2()));
      put(C, sign(a2With("/id", "\"https://validator.example/reports/1\"")));
      put(
          D,
          sign(
              with(
                  a2With("/id", "\"https://validator.example/reports/1\""),
                  "/validFrom",
                  "\"2026-11-02T10:00:01Z\"")));
      put(E, sign(a2With("/id", "\"https://validator.example/reports/2\"")));
      refs.add(pin(F, new byte[] {9}));
      refs.add(refs.get(5));
    }

    private void put(String id, byte[] jws) {
      bytes.put(id, jws);
      base.add(id, jws);
      refs.add(pin(id, jws));
    }

    PreparedEvaluation run(List<ArtifactRef> order) {
      base.reports.clear();
      base.reports.addAll(order);
      return base.prepared();
    }
  }

  /** The state of every distinct ref as text, independent of the listing order. */
  private static Map<ArtifactRef, List<String>> states(List<InventoryEntry> inventory) {
    Map<ArtifactRef, List<String>> states = new HashMap<>();
    for (InventoryEntry e : inventory) {
      String state =
          switch (e) {
            case InventoryEntry.Applicable a -> "applicable";
            case InventoryEntry.Excluded x -> "excluded " + reasons(x);
            case InventoryEntry.Duplicate d -> "duplicate of " + d.primary();
            case InventoryEntry.Quarantined q -> "quarantined " + reasons(q);
          };
      states.computeIfAbsent(e.ref(), k -> new ArrayList<>()).add(state);
    }
    states.values().forEach(Collections::sort);
    return states;
  }

  @Test
  @DisplayName(
      "§11 / §10.2 AC-26: every reportResources entry appears exactly once, in request order, with"
          + " one state")
  void everyEntryOnce() {
    Mixed m = new Mixed();
    PreparedEvaluation prepared = m.run(m.refs);
    List<InventoryEntry> inventory = prepared.inventory();
    assertThat(inventory.stream().map(InventoryEntry::ref).toList()).isEqualTo(m.refs);
    Map<ArtifactRef, List<String>> states = states(inventory);
    // A and B: JCS-equal, one applicable and one duplicate
    List<String> ab = new ArrayList<>(states.get(m.refs.get(0)));
    ab.addAll(states.get(m.refs.get(1)));
    assertThat(ab).hasSize(2).contains("applicable");
    assertThat(states.get(m.refs.get(2))).containsExactly("quarantined [REPORT_ID_EQUIVOCATION]");
    assertThat(states.get(m.refs.get(3))).containsExactly("quarantined [REPORT_ID_EQUIVOCATION]");
    assertThat(states.get(m.refs.get(4))).containsExactly("applicable");
    assertThat(states.get(m.refs.get(5)))
        .containsExactly("duplicate of " + m.refs.get(5), "excluded [REPORT_UNAVAILABLE]");
  }

  @Test
  @DisplayName(
      "§10.1 AC-28: any permutation of reportResources gives the same states, reasons and primaries")
  void permutations() {
    Mixed m = new Mixed();
    Map<ArtifactRef, List<String>> reference = states(m.run(m.refs).inventory());
    List<List<ArtifactRef>> orders = new ArrayList<>();
    permute(new ArrayList<>(m.refs), 0, orders);
    assertThat(orders).hasSize(5040);
    for (int i = 0; i < orders.size(); i += 37) {
      List<ArtifactRef> order = orders.get(i);
      PreparedEvaluation prepared = m.run(order);
      assertThat(prepared.inventory().stream().map(InventoryEntry::ref).toList()).isEqualTo(order);
      assertThat(states(prepared.inventory())).as(order.toString()).isEqualTo(reference);
    }
    List<ArtifactRef> reversed = new ArrayList<>(m.refs);
    Collections.reverse(reversed);
    assertThat(states(m.run(reversed).inventory())).isEqualTo(reference);
  }

  private static void permute(List<ArtifactRef> list, int k, List<List<ArtifactRef>> out) {
    if (k == list.size()) {
      out.add(List.copyOf(list));
      return;
    }
    for (int i = k; i < list.size(); i++) {
      Collections.swap(list, k, i);
      permute(list, k + 1, out);
      Collections.swap(list, k, i);
    }
  }

  @Test
  @DisplayName(
      "§10.1 AC-27: total resolved bytes over the limit → only RESOURCE_LIMIT, no inventory; equal"
          + " is accepted")
  void totalLimit() {
    Case c = new Case();
    byte[] jws = sign(a2());
    c.report(A, jws);
    c.reference(c.reports.getFirst());
    long total = (long) c.profileBytes.length + c.policyBytes.length + jws.length;
    c.limits = EvaluationLimits.DEFAULTS.withMaxTotalResolvedBytes(total - 1);
    assertThat(codes(c.errors())).isEqualTo("RESOURCE_LIMIT");
    c.limits = EvaluationLimits.DEFAULTS.withMaxTotalResolvedBytes(total);
    assertThat(c.prepared().inventory()).hasSize(2);
  }

  @Test
  @DisplayName("§10.1 AC-27: the total limit counts every distinct report")
  void totalLimitSeveralReports() {
    Case c = new Case();
    byte[] x = sign(a2());
    byte[] y = signSpaced(a2());
    c.report(A, x);
    c.report(B, y);
    long total = (long) c.profileBytes.length + c.policyBytes.length + x.length + y.length;
    c.limits = EvaluationLimits.DEFAULTS.withMaxTotalResolvedBytes(total - 1);
    assertThat(codes(c.errors())).isEqualTo("RESOURCE_LIMIT");
  }

  @Test
  @DisplayName("§10.1 AC-29: the same inputs give an equal result under any locale and time zone")
  void localeAndTimeZone() {
    Locale locale = Locale.getDefault();
    TimeZone zone = TimeZone.getDefault();
    Mixed m = new Mixed();
    try {
      PreparedEvaluation reference = m.run(m.refs);
      for (String tag : List.of("tr-TR", "ar-EG", "th-TH-u-nu-thai", "de-DE")) {
        Locale.setDefault(Locale.forLanguageTag(tag));
        for (String tz : List.of("Pacific/Kiritimati", "America/St_Johns", "UTC")) {
          TimeZone.setDefault(TimeZone.getTimeZone(tz));
          assertThat(m.run(m.refs)).as(tag + " " + tz).isEqualTo(reference);
        }
      }
    } finally {
      Locale.setDefault(locale);
      TimeZone.setDefault(zone);
    }
  }

  @Test
  @DisplayName("§10.1 AC-29: no network, file system, clock or global mutable state in eval")
  void noNetworkFilesClockOrGlobalState() throws IOException {
    List<Path> sources;
    try (Stream<Path> files = Files.walk(EVAL)) {
      sources = files.filter(p -> p.toString().endsWith(".java")).toList();
    }
    assertThat(sources).hasSizeGreaterThan(8);
    for (Path p : sources) {
      String s = Files.readString(p, StandardCharsets.UTF_8);
      assertThat(s)
          .as(p.toString())
          .doesNotContain("java.net.")
          .doesNotContain("java.nio.file")
          .doesNotContain("java.io.")
          .doesNotContain("Instant.now")
          .doesNotContain("Clock")
          .doesNotContain("currentTimeMillis")
          .doesNotContain("nanoTime")
          .doesNotContain("System.getenv")
          .doesNotContain("System.getProperty")
          .doesNotContain("Locale")
          .doesNotContain("String.format")
          .doesNotContainPattern("static (?!final)[A-Za-z<>\\[\\], ]+ [a-zA-Z_]+ *(=|;)");
    }
  }

  @Test
  @DisplayName(
      "§11 AC-30: report reason codes are the specification's codes, plus interim"
          + " REPORT_UNAVAILABLE (off-specification#19)")
  void specCodes() {
    assertThat(Arrays.stream(ReportReasonCode.values()).map(ReportReasonCode::specName))
        .containsExactly(
            "REPORT_UNAVAILABLE",
            "DIGEST_MISMATCH",
            "RESOURCE_LIMIT",
            "INVALID_SIGNATURE",
            "UNTRUSTED_ISSUER",
            "INVALID_VALUE",
            "INVALID_TIME",
            "UNSUPPORTED_EXTENSION",
            "SUBJECT_MISMATCH",
            "SCOPE_MISMATCH",
            "NOT_YET_VALID",
            "EXPIRED",
            "REPORT_ID_EQUIVOCATION");
    for (ReportReasonCode code : ReportReasonCode.values()) {
      assertThat(code.specName()).isEqualTo(code.name());
    }
  }

  @Test
  @DisplayName("§11 AC-30: evaluation error codes are only the specification's input codes")
  void errorCodes() throws IOException {
    String sources =
        Files.readString(EVAL.resolve("InputStep.java"), StandardCharsets.UTF_8)
            + Files.readString(EVAL.resolve("EvaluationPreparation.java"), StandardCharsets.UTF_8);
    assertThat(sources)
        .contains("\"INVALID_REQUEST\"")
        .contains("\"INVALID_PROFILE\"")
        .contains("\"POLICY_UNAVAILABLE\"")
        .contains("\"UNSUPPORTED_EXTENSION\"")
        .contains("\"RESOURCE_LIMIT\"");
    String reportSteps = Files.readString(EVAL.resolve("ReportSteps.java"), StandardCharsets.UTF_8);
    assertThat(reportSteps).contains("off-specification/issues/19");
  }
}
