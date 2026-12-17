package com.example.equipment.lending.adapter.inbound.event;

import com.example.equipment.asset.domain.event.AssetRegistered;
import com.example.equipment.asset.domain.event.AssetRetiring;
import com.example.equipment.asset.domain.event.AssetUpdated;
import com.example.equipment.lending.application.AssetCatalogSync;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

/** Receives ledger events synchronously and hands them to the lending Use Case. */
@Component
public class AssetEventListener {

    private final AssetCatalogSync sync;

    public AssetEventListener(AssetCatalogSync sync) {
        this.sync = sync;
    }

    @EventListener
    public void on(AssetRegistered event) {
        sync.describe(event.assetId(), event.assetNumber(), event.name(), event.categoryLabel(), event.location());
    }

    @EventListener
    public void on(AssetUpdated event) {
        sync.describe(event.assetId(), event.assetNumber(), event.name(), event.categoryLabel(), event.location());
    }

    /** May throw {@link IllegalStateException} to veto retirement while the item is lent out. */
    @EventListener
    public void on(AssetRetiring event) {
        sync.retire(event.assetId());
    }
}
