package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.EVALUATED_AT;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.REQUEST_ID;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.body;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.definitions;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.issued;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.jcs;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.requirement;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.resource;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.text;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.valid;

import java.util.List;
import java.util.Objects;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.json.JsonArray;
import org.openfitnessframework.off.core.json.JsonObject;
import org.openfitnessframework.off.core.json.JsonValue;
import org.openfitnessframework.off.core.json.OffJson;
import org.openfitnessframework.off.core.model.AssertionRecord;
import org.openfitnessframework.off.core.model.DecisionResult;
import org.openfitnessframework.off.core.model.FitnessDecision;
import org.openfitnessframework.off.core.model.FitnessReport;

/** Appendix A rebuilt with the producer helpers (AC-19). */
class ProducerAppendixATest {

  @Test
  @DisplayName(
      "Appendix A.5 AC-19: A.2 rebuilt from A.1 with the helpers, issued, pre-flight = A.5 results")
  void appendixA() {
    FitnessReport a2 = body();
    AssertionRecord conformity =
        valid(
            Records.start(requirement(0), "conformity").passed().evidence(List.of("log")).build());
    AssertionRecord height =
        valid(
            Records.start(requirement(1), "heightCompleteness")
                .completed(RecordsTest.COMPLETE, RecordsTest.DETAILS)
                .evidence(List.of("log"))
                .build());
    FitnessReport rebuilt =
        valid(
            FitnessReport.builder()
                .subject(a2.subject())
                .scope(a2.scope())
                .coverage(a2.coverage())
                .issuedAt(a2.issuedAt())
                .assessment(a2.assessment())
                .assertions(List.of(conformity, height))
                .evidence(a2.evidence())
                .build());
    assertThat(rebuilt).isEqualTo(a2);

    IssuedReport report = issued(rebuilt);
    FitnessDecision decision =
        valid(
            Preflight.check(
                RequestAssemblerTest.profile(),
                RequestAssemblerTest.policy(),
                List.of(report.artifact()),
                definitions(),
                REQUEST_ID,
                EVALUATED_AT));

    JsonObject a5 = (JsonObject) OffJson.parse(resource("/spec/a5-decision.json")).value();
    JsonArray expected = (JsonArray) Objects.requireNonNull(a5.members().get("requirementResults"));
    assertThat(
            text(
                jcs(
                    new JsonArray(
                        decision.requirementResults().stream()
                            .map(r -> (JsonValue) r.toJson())
                            .toList()))))
        .isEqualTo(text(jcs(expected)));
    assertThat(decision.result()).isEqualTo(DecisionResult.FIT);
  }
}
