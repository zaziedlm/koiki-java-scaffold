package com.example.equipment.asset.domain.event;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;

/** Published in the updating transaction with the item's new descriptive values. */
@NullMarked
public record AssetUpdated(UUID assetId, String assetNumber, String name, String categoryLabel,
        String location) {
    public AssetUpdated {
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(assetNumber, "assetNumber");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(categoryLabel, "categoryLabel");
        Objects.requireNonNull(location, "location");
    }
}
