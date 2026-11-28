package org.openfitnessframework.off.core.json;

/**
 * Limits the JSON reader enforces while reading (OFF 0.3 §4.1). A value exactly at a limit is
 * accepted; one above is rejected with {@code RESOURCE_LIMIT}.
 *
 * <p>The {@link #DEFAULTS} are: document 16 MiB (16,777,216 bytes), nesting depth 64, string 1 MiB
 * (1,048,576 bytes of UTF-8 after unescaping, member names included), number literal 1,000
 * characters, 100,000 members per object, 100,000 elements per array.
 *
 * @param maxDocumentBytes maximum size of the document in bytes
 * @param maxDepth maximum nesting of objects and arrays; a top-level object or array has depth 1
 * @param maxStringBytes maximum length of a string or member name in UTF-8 bytes after unescaping
 * @param maxNumberLength maximum length of a number literal in characters
 * @param maxObjectMembers maximum number of members of one object
 * @param maxArrayElements maximum number of elements of one array
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record JsonLimits(
    int maxDocumentBytes,
    int maxDepth,
    int maxStringBytes,
    int maxNumberLength,
    int maxObjectMembers,
    int maxArrayElements) {

  /** The default limits of the specification. */
  public static final JsonLimits DEFAULTS =
      new JsonLimits(16 * 1024 * 1024, 64, 1024 * 1024, 1_000, 100_000, 100_000);

  /**
   * Creates limits.
   *
   * @throws IllegalArgumentException if a limit is below 1
   */
  public JsonLimits {
    positive("maxDocumentBytes", maxDocumentBytes);
    positive("maxDepth", maxDepth);
    positive("maxStringBytes", maxStringBytes);
    positive("maxNumberLength", maxNumberLength);
    positive("maxObjectMembers", maxObjectMembers);
    positive("maxArrayElements", maxArrayElements);
  }

  /**
   * Returns a copy with another document size limit.
   *
   * @param value the new limit
   * @return the new limits
   */
  public JsonLimits withMaxDocumentBytes(int value) {
    return new JsonLimits(
        value, maxDepth, maxStringBytes, maxNumberLength, maxObjectMembers, maxArrayElements);
  }

  /**
   * Returns a copy with another depth limit.
   *
   * @param value the new limit
   * @return the new limits
   */
  public JsonLimits withMaxDepth(int value) {
    return new JsonLimits(
        maxDocumentBytes,
        value,
        maxStringBytes,
        maxNumberLength,
        maxObjectMembers,
        maxArrayElements);
  }

  /**
   * Returns a copy with another string length limit.
   *
   * @param value the new limit
   * @return the new limits
   */
  public JsonLimits withMaxStringBytes(int value) {
    return new JsonLimits(
        maxDocumentBytes, maxDepth, value, maxNumberLength, maxObjectMembers, maxArrayElements);
  }

  /**
   * Returns a copy with another number length limit.
   *
   * @param value the new limit
   * @return the new limits
   */
  public JsonLimits withMaxNumberLength(int value) {
    return new JsonLimits(
        maxDocumentBytes, maxDepth, maxStringBytes, value, maxObjectMembers, maxArrayElements);
  }

  /**
   * Returns a copy with another member count limit.
   *
   * @param value the new limit
   * @return the new limits
   */
  public JsonLimits withMaxObjectMembers(int value) {
    return new JsonLimits(
        maxDocumentBytes, maxDepth, maxStringBytes, maxNumberLength, value, maxArrayElements);
  }

  /**
   * Returns a copy with another element count limit.
   *
   * @param value the new limit
   * @return the new limits
   */
  public JsonLimits withMaxArrayElements(int value) {
    return new JsonLimits(
        maxDocumentBytes, maxDepth, maxStringBytes, maxNumberLength, maxObjectMembers, value);
  }

  private static void positive(String name, int value) {
    if (value < 1) {
      throw new IllegalArgumentException(name + " must be at least 1, was " + value);
    }
  }
}
