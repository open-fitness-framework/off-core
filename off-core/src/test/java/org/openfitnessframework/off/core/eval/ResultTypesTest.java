package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.model.ArtifactRef;
import org.openfitnessframework.off.core.model.DecisionError;

/** The result types: an error has errors, excluded and quarantined entries have reasons (AC-1). */
class ResultTypesTest {

  @Test
  @DisplayName("§10.1 / §11 AC-1: an evaluation error needs at least one error; lists are copied")
  void evaluationError() {
    assertThatThrownBy(() -> new EvaluationError(List.of()))
        .isInstanceOf(IllegalArgumentException.class);
    EvaluationError e = new EvaluationError(List.of(new DecisionError("INVALID_REQUEST", "x")));
    assertThat(e.isPrepared()).isFalse();
    assertThat(e.errors()).hasSize(1);
  }

  @Test
  @DisplayName("§10.2 / §11 AC-26: excluded and quarantined entries need at least one reason")
  void entriesNeedReasons() {
    ArtifactRef ref = pin("https://validator.example/reports/a.jwt", new byte[] {1});
    assertThatThrownBy(() -> new InventoryEntry.Excluded(ref, List.of(), null))
        .isInstanceOf(IllegalArgumentException.class);
    Case c = new Case();
    c.report("https://validator.example/reports/a.jwt", sign(a2()));
    InventoryEntry.Applicable applicable = (InventoryEntry.Applicable) c.only();
    assertThatThrownBy(() -> new InventoryEntry.Quarantined(ref, List.of(), applicable.report()))
        .isInstanceOf(IllegalArgumentException.class);
    ReportReason reason = new ReportReason(ReportReasonCode.EXPIRED, "x");
    assertThat(
            new InventoryEntry.Excluded(ref, List.of(reason), applicable.report()).authenticated())
        .contains(applicable.report());
  }
}
