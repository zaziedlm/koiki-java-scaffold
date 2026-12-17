package com.example.equipment.lending.application.query;

import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/** Read models of the lending screens. Never Domain Models. */
public final class LendingViews {

    private LendingViews() {
    }

    /** A lendable item and what is happening to it today. */
    public record LendableAssetView(UUID assetId, String assetNumber, String name, String category,
            String location, boolean active, String todayStatus, String todayLabel) {
    }

    /** One booked period of an item. The requester is shown to staff and to the requester only. */
    public record ScheduleEntry(UUID reservationId, LocalDate startDate, LocalDate endDate, String status,
            String statusLabel, boolean overdue, @Nullable String requesterEmail, boolean mine) {
    }

    /** Item detail with its current and upcoming bookings. */
    public record AssetAvailability(LendableAssetView asset, List<ScheduleEntry> schedule) {
        public AssetAvailability {
            schedule = List.copyOf(schedule);
        }
    }

    /** One reservation with the actions the viewer may take now. */
    public record ReservationView(UUID reservationId, UUID assetId, String assetNumber, String assetName,
            String requesterEmail, LocalDate startDate, LocalDate endDate, String purpose, String status,
            String statusLabel, boolean overdue, @Nullable String decidedByEmail, @Nullable Instant decidedAt,
            @Nullable String decisionComment, @Nullable String lentByEmail, @Nullable Instant lentAt,
            @Nullable String returnedByEmail, @Nullable Instant returnedAt, @Nullable Instant cancelledAt,
            @Nullable String cancelReason, Instant createdAt, long version, boolean mine, Actions actions) {
    }

    /** What the current viewer may do with a reservation. */
    public record Actions(boolean cancelOwn, boolean approve, boolean reject, boolean lend, boolean returnItem,
            boolean cancelByStaff) {
        public boolean any() {
            return cancelOwn || approve || reject || lend || returnItem || cancelByStaff;
        }
    }

    /** Home screen counts for the viewer's roles. */
    public record Dashboard(boolean canRequest, boolean canProcess, long myOpen, long myLent, long requested,
            long readyToLend, long lent, long overdue, List<ReservationView> myRecent) {
        public Dashboard {
            myRecent = List.copyOf(myRecent);
        }
    }

    /** Filters of the staff list. */
    public enum ManageFilter {
        OPEN("未完了（申請中・承認済み・貸出中）"),
        REQUESTED("申請中"),
        APPROVED("承認済み"),
        LENT("貸出中"),
        OVERDUE("延滞"),
        CLOSED("完了・取消・却下"),
        ALL("すべて");

        private final String label;

        ManageFilter(String label) {
            this.label = label;
        }

        public String label() {
            return label;
        }

        public String code() {
            return name();
        }
    }
}
