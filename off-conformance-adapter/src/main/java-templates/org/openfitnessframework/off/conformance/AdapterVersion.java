package org.openfitnessframework.off.conformance;

/** The adapter version, written into this source at build time (no resource access at runtime). */
final class AdapterVersion {

  /** The Maven project version; off-core and the adapter share it. */
  static final String VERSION = "${project.version}";

  private AdapterVersion() {}
}
