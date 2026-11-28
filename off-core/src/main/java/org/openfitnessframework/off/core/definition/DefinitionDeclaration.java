package org.openfitnessframework.off.core.definition;

import java.util.Objects;
import java.util.Optional;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.model.ArtifactRef;

/**
 * A supported definition declared by reference only; its bytes are obtained through PROJ-5 verified
 * resolution by {@link SupportedDefinitions#resolve} (OFF 0.3 §4.3, §7.1).
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §7.1</a>
 */
public final class DefinitionDeclaration {

  private final ArtifactRef ref;
  private final @Nullable DefinitionPlugin plugin;
  private final boolean genericOnly;

  private DefinitionDeclaration(
      ArtifactRef ref, @Nullable DefinitionPlugin plugin, boolean genericOnly) {
    this.ref = Objects.requireNonNull(ref, "ref");
    this.plugin = plugin;
    this.genericOnly = genericOnly;
  }

  /**
   * Declares a definition checked by a plug-in after the generic checks.
   *
   * @param ref the exact reference
   * @param plugin the plug-in
   * @return the declaration
   */
  public static DefinitionDeclaration withPlugin(ArtifactRef ref, DefinitionPlugin plugin) {
    return new DefinitionDeclaration(ref, Objects.requireNonNull(plugin, "plugin"), false);
  }

  /**
   * Declares a definition checked by the generic checks only.
   *
   * @param ref the exact reference
   * @return the declaration
   */
  public static DefinitionDeclaration genericOnly(ArtifactRef ref) {
    return new DefinitionDeclaration(ref, null, true);
  }

  /**
   * Declares a definition with any combination; exactly one of plug-in and "generic only" is valid.
   *
   * @param ref the exact reference
   * @param plugin the plug-in, or {@code null}
   * @param genericOnly the "generic only" flag
   * @return the declaration
   */
  public static DefinitionDeclaration of(
      ArtifactRef ref, @Nullable DefinitionPlugin plugin, boolean genericOnly) {
    return new DefinitionDeclaration(ref, plugin, genericOnly);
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
   * Returns the plug-in.
   *
   * @return the plug-in, or empty
   */
  public Optional<DefinitionPlugin> plugin() {
    return Optional.ofNullable(plugin);
  }

  /**
   * Tells whether the declaration is marked "generic only".
   *
   * @return the flag
   */
  public boolean isGenericOnly() {
    return genericOnly;
  }

  /** Adds the resolved bytes. */
  DefinitionEntry withBytes(byte[] bytes) {
    return DefinitionEntry.of(ref, bytes, plugin, genericOnly);
  }
}
