package org.openfitnessframework.off.core;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class OffCoreTest {

  @Test
  @DisplayName("implements OFF 0.3-draft")
  void specVersion() {
    assertThat(OffCore.SPEC_VERSION).isEqualTo("0.3-draft");
  }

  @Test
  @DisplayName("core-only: supports no extensions")
  void noExtensions() {
    assertThat(OffCore.supportedExtensions()).isEmpty();
  }
}
