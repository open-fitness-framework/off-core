package org.openfitnessframework.off.conformance;

import java.io.PrintStream;

/**
 * Entry point of the conformance adapter (PROJ-13).
 *
 * <p>Usage: {@code evaluate|verify|validate|sign --case <dir> --out <file> [--pretty]} and {@code
 * info --out <file> [--pretty]}. The result is written only to the {@code --out} file; stdout stays
 * empty and diagnostics go to stderr. Exit codes: {@code 0} a result was written, {@code 2} usage
 * error or invalid case content, {@code 3} internal error.
 */
public final class Main {

  private static final String SLF4J_VERBOSITY = "slf4j.internal.verbosity";

  private Main() {}

  /**
   * Runs the adapter and exits with its exit code.
   *
   * @param args command-line arguments
   */
  public static void main(String[] args) {
    // the JSON Schema library logs through SLF4J; without a provider SLF4J would print three
    // warning lines to stderr on every run, which is noise for the conformance runner
    if (System.getProperty(SLF4J_VERBOSITY) == null) {
      System.setProperty(SLF4J_VERBOSITY, "ERROR");
    }
    System.exit(run(args, System.err));
  }

  /** Runs the adapter without exiting the JVM. */
  static int run(String[] args, PrintStream err) {
    return new Adapter(err).run(args);
  }
}
