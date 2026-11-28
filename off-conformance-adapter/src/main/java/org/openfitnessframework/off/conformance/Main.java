package org.openfitnessframework.off.conformance;

import java.io.PrintStream;
import org.openfitnessframework.off.core.OffCore;

/** Entry point of the conformance adapter. The protocol commands follow with PROJ-13. */
public final class Main {

  /** Exit code for a usage error. */
  static final int EXIT_USAGE = 2;

  private Main() {}

  /**
   * Runs the adapter.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    System.exit(run(System.err));
  }

  static int run(PrintStream err) {
    err.println(
        "off-conformance-adapter for OFF "
            + OffCore.SPEC_VERSION
            + ": protocol commands are not implemented yet (PROJ-13).");
    return EXIT_USAGE;
  }
}
