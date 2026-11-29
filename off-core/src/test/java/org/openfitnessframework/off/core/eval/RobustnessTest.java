package org.openfitnessframework.off.core.eval;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.openfitnessframework.off.core.eval.EvalFixtures.*;

import java.io.IOException;
import java.util.Random;
import java.util.Set;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.OffException;
import org.openfitnessframework.off.core.resolve.ArtifactResolver;

/** Hostile inputs never throw; only resolver I/O failures propagate (§10.1, §10.2; AC-1). */
class RobustnessTest {

  @Test
  @DisplayName("§10.2 AC-1: 300 mutated report JWS never throw and are never applicable")
  void mutatedReports() {
    byte[] jws = sign(a2());
    Random random = new Random(49);
    for (int i = 0; i < 300; i++) {
      byte[] mutated = jws.clone();
      int flips = 1 + random.nextInt(3);
      for (int f = 0; f < flips; f++) {
        int at = random.nextInt(mutated.length);
        byte b = (byte) (32 + random.nextInt(95));
        mutated[at] = b == mutated[at] ? (byte) (b == 'A' ? 'B' : 'A') : b;
      }
      Case c = new Case();
      c.report("https://validator.example/reports/m.jwt", mutated);
      InventoryEntry entry = c.only();
      assertThat(entry).as("mutation " + i).isInstanceOf(InventoryEntry.Excluded.class);
      assertThat(reasons(entry)).hasSize(1);
    }
  }

  @Test
  @DisplayName("§10.1 AC-1: 300 mutated request documents never throw")
  void mutatedRequests() {
    Case c = new Case();
    byte[] request = c.requestBytes();
    Random random = new Random(9);
    for (int i = 0; i < 300; i++) {
      byte[] mutated = request.clone();
      mutated[random.nextInt(mutated.length)] = (byte) random.nextInt(256);
      PreparationResult result =
          EvaluationPreparation.prepare(
              mutated, c.resolver(), Set.of(c.policyRef()), c.definitions, c.limits);
      assertThat(result).as("mutation " + i).isNotNull();
    }
  }

  @Test
  @DisplayName("§4.3 AC-1: an I/O failure of the resolver propagates as OffException")
  void resolverFailure() {
    Case c = new Case();
    ArtifactResolver failing =
        ref -> {
          throw new OffException("disk gone", new IOException("boom"));
        };
    assertThatThrownBy(() ->
            EvaluationPreparation.prepare(
                c.requestBytes(), failing, Set.of(c.policyRef()), c.definitions, c.limits))
        .isInstanceOf(OffException.class);
  }
}
