package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.eval.DecisionFixtures.*;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.jose.ReportSigner;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessReportCredential;

/** Appendix A.5 reproduced end to end (AC-28). */
class DecisionAppendixATest {

  @Test
  @DisplayName(
      "§10 / §11 / Appendix A.5 AC-28: A.1–A.4 give the A.5 decision except request and id")
  void appendixA5() {
    Case c = decisionCase();
    byte[] jws =
        ReportSigner.sign(FitnessReportCredential.read(jcs(report())).value(), KID, signer(1));
    c.report("https://validator.example/reports/2026-0042.jwt", jws);
    byte[] request = c.requestBytes();
    var requestRef = pin(REQUEST_ID, request);
    c.add(REQUEST_ID, request);

    FitnessDecision decision =
        evaluator(c).evaluate(requestRef, "https://example.org/decisions/mine", DECIDED_AT);

    JsonValue expected = OffJson.parse(resource("/spec/a5-decision.json")).value();
    expected = with(expected, "/request", requestRef.toJson());
    expected = with(expected, "/id", "\"https://example.org/decisions/mine\"");
    assertThat(text(decision)).isEqualTo(new String(jcs(expected), StandardCharsets.UTF_8));
    assertThat(FitnessDecision.read(bytes(decision)).value()).isEqualTo(decision);
  }
}
