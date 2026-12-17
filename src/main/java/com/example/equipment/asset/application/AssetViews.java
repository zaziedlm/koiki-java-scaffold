package com.example.equipment.asset.application;

import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Read models and inputs of the ledger Use Cases. */
public final class AssetViews {

    private AssetViews() {
    }

    /** Descriptive values entered on the ledger screens. */
    public record AssetInput(String name, String categoryCode, String location, @Nullable String note) {
    }

    /** One ledger row. */
    public record AssetSummary(UUID assetId, String assetNumber, String name, String categoryLabel,
            String location, boolean retired) {
    }

    /** One item with the version needed for optimistic updates. */
    public record AssetDetail(UUID assetId, String assetNumber, String name, String categoryCode,
            String categoryLabel, String location, @Nullable String note, boolean retired,
            @Nullable Instant retiredAt, Instant registeredAt, Instant updatedAt, long version) {
    }
}
