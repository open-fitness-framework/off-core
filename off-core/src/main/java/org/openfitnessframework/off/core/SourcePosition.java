package org.openfitnessframework.off.core;

/**
 * A position in the bytes of a JSON document, reported for syntax, encoding and limit errors.
 *
 * @param byteOffset offset of the offending byte, counted from 0
 * @param line line number, counted from 1; a line ends at a line feed (U+000A)
 * @param column column number, counted from 1 in characters (code points) of the line
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public record SourcePosition(long byteOffset, int line, int column) {

  /**
   * Creates a position.
   *
   * @throws IllegalArgumentException if the offset is negative or line or column is below 1
   */
  public SourcePosition {
    if (byteOffset < 0 || line < 1 || column < 1) {
      throw new IllegalArgumentException(
          "invalid position: offset " + byteOffset + ", line " + line + ", column " + column);
    }
  }

  @Override
  public String toString() {
    return "byte " + byteOffset + " (line " + line + ", column " + column + ")";
  }
}
