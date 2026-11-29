package org.openfitnessframework.off.core.eval;

/** Counts the verified bytes of one evaluation against the total limit (§10.1). Not thread-safe. */
final class ByteBudget {

  private final long max;
  private long total;

  ByteBudget(long max) {
    this.max = max;
  }

  /**
   * Adds resolved bytes.
   *
   * @param bytes the number of bytes
   * @return {@code false} once the total exceeds the limit
   */
  boolean add(long bytes) {
    total += bytes;
    return !isExceeded();
  }

  boolean isExceeded() {
    return total > max;
  }

  long total() {
    return total;
  }

  long max() {
    return max;
  }
}
