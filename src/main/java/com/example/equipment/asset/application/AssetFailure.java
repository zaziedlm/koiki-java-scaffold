package com.example.equipment.asset.application;

/** Safe failure categories of the ledger Use Cases. */
public enum AssetFailure {
    INVALID_INPUT,
    DUPLICATE_ASSET_NUMBER,
    NOT_FOUND,
    CONCURRENT_MODIFICATION,
    ALREADY_RETIRED,
    /** Another module vetoed retirement, e.g. the item is lent out. */
    RETIRE_BLOCKED
}
