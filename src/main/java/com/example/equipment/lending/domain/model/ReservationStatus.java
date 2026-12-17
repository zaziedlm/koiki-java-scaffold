package com.example.equipment.lending.domain.model;

import java.util.EnumSet;
import java.util.Set;

/** Life cycle of a reservation. */
public enum ReservationStatus {
    REQUESTED,
    APPROVED,
    REJECTED,
    CANCELLED,
    LENT,
    RETURNED;

    /** Statuses that still hold the item for their period. */
    public static Set<ReservationStatus> holding() {
        return EnumSet.of(REQUESTED, APPROVED, LENT);
    }

    /** Statuses that a requester or staff member may still cancel. */
    public static Set<ReservationStatus> cancellable() {
        return EnumSet.of(REQUESTED, APPROVED);
    }
}
