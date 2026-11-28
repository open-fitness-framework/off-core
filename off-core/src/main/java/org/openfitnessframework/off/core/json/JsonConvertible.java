package org.openfitnessframework.off.core.json;

/**
 * An object that has a JSON tree, such as every OFF model type.
 *
 * <p>Everything off-core writes is the JCS form of this tree (OFF 0.3 §4.1).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §4.1</a>
 */
public interface JsonConvertible {

  /**
   * Converts this object to a JSON tree.
   *
   * @return the JSON tree
   */
  JsonValue toJson();
}
