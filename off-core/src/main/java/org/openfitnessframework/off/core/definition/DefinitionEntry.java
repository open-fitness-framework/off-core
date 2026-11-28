package org.openfitnessframework.off.core.definition;

import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * One entry of a set of supported definitions: the exact {@code ArtifactRef}, the bytes of the
 * {@code AssertionDefinition} document, and either a plug-in or the explicit "generic only" choice
 * (OFF 0.3 §7.1).
 *
 * <p>The entry itself is not checked; {@link SupportedDefinitions#build} reports every problem,
 * including an entry with neither or both choices. The bytes are copied in and out.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1</a>
 */
public final class DefinitionEntry {

  private final ArtifactRef ref;
  private final byte[] bytes;
  private final @Nullable DefinitionPlugin plugin;
  private final boolean genericOnly;

  private DefinitionEntry(
      ArtifactRef ref, byte[] bytes, @Nullable DefinitionPlugin plugin, boolean genericOnly) {
    this.ref = Objects.requireNonNull(ref, "ref");
    this.bytes = Objects.requireNonNull(bytes, "bytes").clone();
    this.plugin = plugin;
    this.genericOnly = genericOnly;
  }

  /**
   * Creates an entry whose definition is checked by a plug-in after the generic checks.
   *
   * @param ref the exact reference
   * @param bytes the definition document
   * @param plugin the plug-in
   * @return the entry
   */
  public static DefinitionEntry withPlugin(ArtifactRef ref, byte[] bytes, DefinitionPlugin plugin) {
    return new DefinitionEntry(ref, bytes, Objects.requireNonNull(plugin, "plugin"), false);
  }

  /**
   * Creates an entry whose definition is checked by the generic checks only.
   *
   * @param ref the exact reference
   * @param bytes the definition document
   * @return the entry
   */
  public static DefinitionEntry genericOnly(ArtifactRef ref, byte[] bytes) {
    return new DefinitionEntry(ref, bytes, null, true);
  }

  /**
   * Creates an entry with any combination; exactly one of plug-in and "generic only" is valid.
   *
   * @param ref the exact reference
   * @param bytes the definition document
   * @param plugin the plug-in, or {@code null}
   * @param genericOnly the "generic only" flag
   * @return the entry
   */
  public static DefinitionEntry of(
      ArtifactRef ref, byte[] bytes, @Nullable DefinitionPlugin plugin, boolean genericOnly) {
    return new DefinitionEntry(ref, bytes, plugin, genericOnly);
  }

  /**
   * Returns the reference.
   *
   * @return the exact reference
   */
  public ArtifactRef ref() {
    return ref;
  }

  /**
   * Returns a copy of the definition bytes.
   *
   * @return the bytes
   */
  public byte[] bytes() {
    return bytes.clone();
  }

  /**
   * Returns the plug-in.
   *
   * @return the plug-in, or empty
   */
  public Optional<DefinitionPlugin> plugin() {
    return Optional.ofNullable(plugin);
  }

  /**
   * Tells whether the entry is marked "generic only".
   *
   * @return the flag
   */
  public boolean isGenericOnly() {
    return genericOnly;
  }

  @Override
  public String toString() {
    return "DefinitionEntry[ref="
        + ref
        + ", length="
        + bytes.length
        + ", plugin="
        + (plugin != null)
        + ", genericOnly="
        + genericOnly
        + "]";
  }
}
