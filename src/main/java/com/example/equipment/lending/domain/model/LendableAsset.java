package com.example.equipment.lending.domain.model;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import java.time.Instant;
import java.util.UUID;

/**
 * The lending module's own copy of a ledger item, maintained from asset events. It is also the
 * row locked while period conflicts are checked, so that two requests cannot both win.
 */
@Entity(name = "LendableAsset")
@Table(name = "lending_asset")
public class LendableAsset {

    @Id
    @Column(name = "asset_id", nullable = false, updatable = false)
    private UUID assetId;

    @Column(name = "asset_number", nullable = false, length = 30)
    private String assetNumber;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "category", nullable = false, length = 30)
    private String category;

    @Column(name = "location", nullable = false, length = 100)
    private String location;

    @Column(name = "active", nullable = false)
    private boolean active;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    protected LendableAsset() {
        this.assetId = new UUID(0L, 0L);
        this.assetNumber = "";
        this.name = "";
        this.category = "";
        this.location = "";
        this.updatedAt = Instant.EPOCH;
    }

    public LendableAsset(UUID assetId, String assetNumber, String name, String category, String location,
            Instant now) {
        this.assetId = assetId;
        this.assetNumber = assetNumber;
        this.name = name;
        this.category = category;
        this.location = location;
        this.active = true;
        this.updatedAt = now;
    }

    /** Applies the ledger's new descriptive values. */
    public void describe(String newAssetNumber, String newName, String newCategory, String newLocation,
            Instant now) {
        this.assetNumber = newAssetNumber;
        this.name = newName;
        this.category = newCategory;
        this.location = newLocation;
        this.updatedAt = now;
    }

    /** The item left service; no new reservation may use it. */
    public void withdraw(Instant now) {
        this.active = false;
        this.updatedAt = now;
    }

    public UUID assetId() {
        return assetId;
    }

    public String assetNumber() {
        return assetNumber;
    }

    public String name() {
        return name;
    }

    public String category() {
        return category;
    }

    public String location() {
        return location;
    }

    public boolean active() {
        return active;
    }
}
