package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.jose.ReportSigner;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

/** Appendix A.1–A.4 end to end up to the prepared evaluation (AC-31). */
class AppendixATest {

  @Test
  @DisplayName(
      "§10.1 / §10.2 / Appendix A AC-31: A.1–A.4 give a prepared evaluation with the one report"
          + " applicable")
  void appendixA() {
    Case c = new Case();
    byte[] jws = ReportSigner.sign(FitnessReportCredential.read(jcs(a2())).value(), KID, signer(1));
    var ref = c.report("https://validator.example/reports/2026-0042.jwt", jws);

    PreparedEvaluation prepared = c.prepared();

    assertThat(prepared.request().id()).isEqualTo("https://city.example/evaluations/2026-11-28-1");
    assertThat(prepared.profile().id()).isEqualTo("https://profiles.example.org/building-heights");
    assertThat(prepared.policy().id()).isEqualTo("https://city.example/policies/off");
    assertThat(prepared.checkedProfile().unsupported()).hasSize(2);
    assertThat(prepared.inventory()).hasSize(1);
    InventoryEntry entry = prepared.inventory().getFirst();
    assertThat(entry).isInstanceOf(InventoryEntry.Applicable.class);
    InventoryEntry.Applicable applicable = (InventoryEntry.Applicable) entry;
    assertThat(applicable.ref()).isEqualTo(ref);
    assertThat(applicable.report().credential().id()).isEqualTo(REPORT_ID);
    assertThat(applicable.report().kid()).isEqualTo(KID);
    assertThat(applicable.report().key()).isEqualTo(signer(1).p256PublicKey());
  }
}
