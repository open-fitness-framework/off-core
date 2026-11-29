package org.openfitnessframework.off.core.produce;

import java.util.Objects;
import org.jspecify.annotations.Nullable;
import org.openfitnessframework.off.core.Validation;
import org.openfitnessframework.off.core.canon.Digests;
import org.openfitnessframework.off.core.model.EvidenceItem;
import org.openfitnessframework.off.core.model.EvidenceRole;

/**
 * Creates evidence items from the bytes of the evidence artifact (OFF 0.3 §6.4).
 *
 * <p>{@code resource.digest} is the SHA-256 of exactly the given bytes (PROJ-5). The item is read
 * with {@link EvidenceItem#read}, so it passes the PROJ-4 checks or all violations are returned
 * with pointers relative to the item ({@code INVALID_LOCAL_ID}, {@code INVALID_URI}, {@code
 * HTTPS_REQUIRED}, {@code FRAGMENT_NOT_ALLOWED}, {@code INVALID_MEDIA_TYPE}, …). Stateless and
 * thread-safe.
 *
 * @see <a href="https://github.com/open-fitness-framework/off-specification">OFF 0.3 §6.4</a>
 */
public final class EvidenceItems {

  private EvidenceItems() {}

  /**
   * Creates an evidence item without description.
   *
   * @param id the local evidence identifier
   * @param resourceId the {@code id} of the evidence artifact ({@code resource.id})
   * @param bytes the exact bytes of the evidence artifact; not modified
   * @param href where the artifact can be retrieved, an HTTPS URI
   * @param mediaType the media type of the artifact
   * @param role the role of the evidence
   * @return the item or all violations
   */
  public static Validation<EvidenceItem> item(
      String id,
      String resourceId,
      byte[] bytes,
      String href,
      String mediaType,
      EvidenceRole role) {
    return item(id, resourceId, bytes, href, mediaType, role, null);
  }

  /**
   * Creates an evidence item.
   *
   * @param id the local evidence identifier
   * @param resourceId the {@code id} of the evidence artifact ({@code resource.id})
   * @param bytes the exact bytes of the evidence artifact; not modified
   * @param href where the artifact can be retrieved, an HTTPS URI
   * @param mediaType the media type of the artifact
   * @param role the role of the evidence
   * @param description optional description, {@code null} for absent
   * @return the item or all violations
   */
  public static Validation<EvidenceItem> item(
      String id,
      String resourceId,
      byte[] bytes,
      String href,
      String mediaType,
      EvidenceRole role,
      @Nullable String description) {
    Objects.requireNonNull(id, "id");
    Objects.requireNonNull(resourceId, "resourceId");
    Objects.requireNonNull(bytes, "bytes");
    Objects.requireNonNull(href, "href");
    Objects.requireNonNull(mediaType, "mediaType");
    Objects.requireNonNull(role, "role");
    return EvidenceItem.read(
        Json.object(
            "id",
            Json.str(id),
            "resource",
            Json.ref(resourceId, Digests.sha256(bytes)),
            "href",
            Json.str(href),
            "mediaType",
            Json.str(mediaType),
            "role",
            Json.str(role.specName()),
            "description",
            Json.str(description)));
  }
}
