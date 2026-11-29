package org.openfitnessframework.off.core.produce;

/** The off-core version, written into this source at build time (no resource access at runtime). */
final class OffCoreVersion {

  /** The Maven project version of off-core. */
  static final String VERSION = "${project.version}";

  private OffCoreVersion() {}
}
