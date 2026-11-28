package org.openfitnessframework.off.conformance;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.Test;

class MainTest {

  @Test
  void reportsUsageErrorUntilImplemented() {
    var buffer = new ByteArrayOutputStream();
    int exit = Main.run(new PrintStream(buffer, true, StandardCharsets.UTF_8));
    assertThat(exit).isEqualTo(Main.EXIT_USAGE);
    assertThat(buffer.toString(StandardCharsets.UTF_8)).contains("0.3-draft");
  }
}
