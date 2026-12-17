package com.example.equipment.asset.application;

import java.util.Objects;

/** Ledger Use Case failure. */
public final class AssetOperationException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    private final AssetFailure failure;

    public AssetOperationException(AssetFailure failure) {
        super("Asset operation failed: " + failure);
        this.failure = Objects.requireNonNull(failure, "failure");
    }

    public AssetFailure failure() {
        return failure;
    }
}
