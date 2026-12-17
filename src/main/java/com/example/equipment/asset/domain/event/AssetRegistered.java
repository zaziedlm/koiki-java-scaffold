package com.example.equipment.asset.domain.event;

import java.util.Objects;
import java.util.UUID;
import org.jspecify.annotations.NullMarked;

/** Published in the registering transaction when a new item enters the ledger. */
@NullMarked
public record AssetRegistered(UUID assetId, String assetNumber, String name, String categoryLabel,
        String location) {
    public AssetRegistered {
        Objects.requireNonNull(assetId, "assetId");
        Objects.requireNonNull(assetNumber, "assetNumber");
        Objects.requireNonNull(name, "name");
        Objects.requireNonNull(categoryLabel, "categoryLabel");
        Objects.requireNonNull(location, "location");
    }
}
