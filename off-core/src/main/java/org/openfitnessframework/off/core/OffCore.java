package org.openfitnessframework.off.core;

import java.util.List;

/** Facts about this implementation of the Open Fitness Framework (OFF). */
public final class OffCore {

  /** The OFF specification version this library implements. */
  public static final String SPEC_VERSION = "0.3-draft";

  private OffCore() {}

  /**
   * Returns the OFF extensions this library supports.
   *
   * <p>The first version implements the OFF core only. Objects that declare an extension are
   * rejected with {@code UNSUPPORTED_EXTENSION}.
   *
   * @return the identifiers of the supported extensions, empty for the core-only version
   */
  public static List<String> supportedExtensions() {
    return List.of();
  }
}
