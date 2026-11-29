/**
 * Command-line adapter that lets the off-conformance suite test OFF Core (PROJ-13).
 *
 * <p>Exports no API; it is run with {@code java -jar} or the launcher script.
 */
module org.openfitnessframework.off.conformance {
  requires static org.jspecify;
  requires info.picocli;
  requires org.openfitnessframework.off.core;
}
