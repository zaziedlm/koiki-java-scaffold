package com.example.equipment.asset.adapter.outbound.persistence;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.time.Instant;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** One physical item of the equipment ledger. */
@Entity(name = "AssetItem")
@Table(name = "asset_item")
public class AssetItemEntity {

    public static final String ACTIVE = "ACTIVE";
    public static final String RETIRED = "RETIRED";

    @Id
    @Column(name = "asset_id", nullable = false, updatable = false)
    private UUID assetId;

    @Column(name = "asset_number", nullable = false, updatable = false, length = 30)
    private String assetNumber;

    @Column(name = "name", nullable = false, length = 100)
    private String name;

    @Column(name = "category", nullable = false, length = 30)
    private String category;

    @Column(name = "location", nullable = false, length = 100)
    private String location;

    @Column(name = "note", length = 500)
    private @Nullable String note;

    @Column(name = "status", nullable = false, length = 20)
    private String status;

    @Column(name = "retired_at")
    private @Nullable Instant retiredAt;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected AssetItemEntity() {
        this.assetId = new UUID(0L, 0L);
        this.assetNumber = "";
        this.name = "";
        this.category = "";
        this.location = "";
        this.status = ACTIVE;
        this.createdAt = Instant.EPOCH;
        this.updatedAt = Instant.EPOCH;
    }

    public AssetItemEntity(UUID assetId, String assetNumber, String name, String category, String location,
            @Nullable String note, Instant now) {
        this.assetId = assetId;
        this.assetNumber = assetNumber;
        this.name = name;
        this.category = category;
        this.location = location;
        this.note = note;
        this.status = ACTIVE;
        this.createdAt = now;
        this.updatedAt = now;
    }

    public void describe(String newName, String newCategory, String newLocation, @Nullable String newNote,
            Instant now) {
        this.name = newName;
        this.category = newCategory;
        this.location = newLocation;
        this.note = newNote;
        this.updatedAt = now;
    }

    public void retire(Instant now) {
        this.status = RETIRED;
        this.retiredAt = now;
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

    public @Nullable String note() {
        return note;
    }

    public String status() {
        return status;
    }

    public boolean retired() {
        return RETIRED.equals(status);
    }

    public @Nullable Instant retiredAt() {
        return retiredAt;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public Instant updatedAt() {
        return updatedAt;
    }

    public long version() {
        return version;
    }
}
