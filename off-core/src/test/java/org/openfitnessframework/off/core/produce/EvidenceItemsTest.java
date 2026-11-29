package org.openfitnessframework.off.core.produce;

import static org.assertj.core.api.Assertions.assertThat;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.codesAndPointers;
import static org.openfitnessframework.off.core.produce.ProduceFixtures.valid;

import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.EvidenceItem;
import org.openfitnessframework.off.core.model.EvidenceRole;

/** Evidence items from bytes (AC-5). */
class EvidenceItemsTest {

  static final byte[] LOG = "{\"run\": 8812}\n".getBytes(StandardCharsets.UTF_8);
  static final String LOG_ID = "https://validator.example/runs/8812/log.json";

  @Test
  @DisplayName("§6.4 AC-5: resource.digest is the SHA-256 of exactly the given bytes")
  void digestFromBytes() {
    byte[] bytes = LOG.clone();
    EvidenceItem item =
        valid(
            EvidenceItems.item("log", LOG_ID, bytes, LOG_ID, "application/json", EvidenceRole.LOG));
    assertThat(item.id()).isEqualTo("log");
    assertThat(item.resource().id()).isEqualTo(LOG_ID);
    assertThat(item.resource().digest()).isEqualTo(Digests.sha256(LOG));
    assertThat(Digests.verify(item.resource(), LOG).isValid()).isTrue();
    assertThat(item.href()).isEqualTo(LOG_ID);
    assertThat(item.mediaType()).isEqualTo("application/json");
    assertThat(item.role()).isEqualTo(EvidenceRole.LOG);
    assertThat(item.description()).isNull();
    assertThat(bytes).isEqualTo(LOG);
    assertThat(EvidenceItem.read(item.toJson()).value()).isEqualTo(item);
  }

  @Test
  @DisplayName("§6.4 AC-5: other bytes give another digest; a description is kept")
  void otherBytesAndDescription() {
    EvidenceItem item =
        valid(
            EvidenceItems.item(
                "result",
                LOG_ID,
                new byte[0],
                LOG_ID,
                "application/json",
                EvidenceRole.RESULT,
                "Empty result."));
    assertThat(item.resource().digest().value())
        .isEqualTo("e3b0c44298fc1c149afbf4c8996fb92427ae41e4649b934ca495991b7852b855");
    assertThat(item.description()).isEqualTo("Empty result.");
  }

  @Test
  @DisplayName("§6.4 AC-5: the PROJ-4 checks run; violations at their pointers")
  void checks() {
    assertThat(
            codesAndPointers(
                EvidenceItems.item(
                        "not a local id!",
                        "not a uri",
                        LOG,
                        "http://insecure.example/log.json",
                        "application/json",
                        EvidenceRole.LOG)
                    .violations()))
        .containsExactly(
            "INVALID_LOCAL_ID /id", "INVALID_URI /resource/id", "HTTPS_REQUIRED /href");
  }
}
