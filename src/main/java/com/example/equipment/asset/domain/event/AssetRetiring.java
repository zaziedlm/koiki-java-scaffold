package com.example.equipment.asset.domain.event;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;

/**
 * Published synchronously, inside the retiring transaction, before an item leaves service.
 *
 * <p>A listener that must keep the item (for example because it is lent out) vetoes the
 * retirement by throwing {@link IllegalStateException}; the whole transaction then rolls back.
 */
@NullMarked
public record AssetRetiring(UUID assetId) {
    public AssetRetiring {
        Objects.requireNonNull(assetId, "assetId");
    }
}
