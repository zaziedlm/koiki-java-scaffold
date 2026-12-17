package com.example.equipment.lending.domain.model;

import static com.example.equipment.lending.domain.model.ReservationRuleViolation.Rule;

import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.EnumType;
import jakarta.persistence.Enumerated;
import jakarta.persistence.Id;
import jakarta.persistence.Table;
import jakarta.persistence.Version;
import java.text.Normalizer;
import java.time.Instant;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.UUID;
import org.jspecify.annotations.Nullable;

/**
 * Reservation of one item for an inclusive date range (Domain Model and JPA Entity).
 *
 * <pre>
 * REQUESTED --approve--> APPROVED --lend--> LENT --return--> RETURNED
 *     |--reject--> REJECTED   |
 *     +---cancel---> CANCELLED <--cancel--+
 * </pre>
 *
 * Rules that need other reservations (period conflicts) are checked by the Use Case under a lock
 * on the item; everything about this reservation alone is enforced here.
 */
@Entity(name = "LendingReservation")
@Table(name = "lending_reservation")
public class Reservation {

    /** Longest reservation, in days including both ends. */
    public static final int MAX_DAYS = 14;
    /** How far ahead a reservation may start, in days from today. */
    public static final int MAX_DAYS_AHEAD = 90;

    @Id
    @Column(name = "reservation_id", nullable = false, updatable = false)
    private UUID id;

    @Column(name = "asset_id", nullable = false, updatable = false)
    private UUID assetId;

    @Column(name = "requester_id", nullable = false, updatable = false)
    private UUID requesterId;

    @Column(name = "start_date", nullable = false, updatable = false)
    private LocalDate startDate;

    @Column(name = "end_date", nullable = false, updatable = false)
    private LocalDate endDate;

    @Column(name = "purpose", nullable = false, updatable = false, length = 200)
    private String purpose;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 20)
    private ReservationStatus status;

    @Column(name = "decided_by")
    private @Nullable UUID decidedBy;

    @Column(name = "decided_at")
    private @Nullable Instant decidedAt;

    @Column(name = "decision_comment", length = 500)
    private @Nullable String decisionComment;

    @Column(name = "lent_by")
    private @Nullable UUID lentBy;

    @Column(name = "lent_at")
    private @Nullable Instant lentAt;

    @Column(name = "returned_by")
    private @Nullable UUID returnedBy;

    @Column(name = "returned_at")
    private @Nullable Instant returnedAt;

    @Column(name = "cancelled_by")
    private @Nullable UUID cancelledBy;

    @Column(name = "cancelled_at")
    private @Nullable Instant cancelledAt;

    @Column(name = "cancel_reason", length = 200)
    private @Nullable String cancelReason;

    @Column(name = "created_at", nullable = false, updatable = false)
    private Instant createdAt;

    @Column(name = "updated_at", nullable = false)
    private Instant updatedAt;

    @Version
    @Column(name = "version", nullable = false)
    private long version;

    protected Reservation() {
        this.id = new UUID(0L, 0L);
        this.assetId = new UUID(0L, 0L);
        this.requesterId = new UUID(0L, 0L);
        this.startDate = LocalDate.EPOCH;
        this.endDate = LocalDate.EPOCH;
        this.purpose = "";
        this.status = ReservationStatus.REQUESTED;
        this.createdAt = Instant.EPOCH;
        this.updatedAt = Instant.EPOCH;
    }

    private Reservation(UUID assetId, UUID requesterId, LocalDate startDate, LocalDate endDate, String purpose,
            Instant now) {
        this.id = UUID.randomUUID();
        this.assetId = assetId;
        this.requesterId = requesterId;
        this.startDate = startDate;
        this.endDate = endDate;
        this.purpose = purpose;
        this.status = ReservationStatus.REQUESTED;
        this.createdAt = now;
        this.updatedAt = now;
    }

    /** Creates a request after checking the period against today and the purpose. */
    public static Reservation request(UUID assetId, UUID requesterId, LocalDate startDate, LocalDate endDate,
            String purpose, LocalDate today, Instant now) {
        if (endDate.isBefore(startDate)) {
            throw new ReservationRuleViolation(Rule.PERIOD_REVERSED);
        }
        if (startDate.isBefore(today)) {
            throw new ReservationRuleViolation(Rule.START_IN_PAST);
        }
        if (ChronoUnit.DAYS.between(today, startDate) > MAX_DAYS_AHEAD) {
            throw new ReservationRuleViolation(Rule.START_TOO_FAR_AHEAD);
        }
        if (ChronoUnit.DAYS.between(startDate, endDate) + 1 > MAX_DAYS) {
            throw new ReservationRuleViolation(Rule.PERIOD_TOO_LONG);
        }
        return new Reservation(assetId, requesterId, startDate, endDate, text(purpose, 200, Rule.PURPOSE_INVALID),
                now);
    }

    /** Staff approval. The requester may not approve their own reservation. */
    public void approve(UUID staffId, @Nullable String comment, Instant now) {
        require(ReservationStatus.REQUESTED);
        requireOtherThanRequester(staffId);
        String text = optionalText(comment);
        this.status = ReservationStatus.APPROVED;
        this.decidedBy = staffId;
        this.decidedAt = now;
        this.decisionComment = text;
        this.updatedAt = now;
    }

    /** Staff rejection with a mandatory reason. */
    public void reject(UUID staffId, String reason, Instant now) {
        require(ReservationStatus.REQUESTED);
        requireOtherThanRequester(staffId);
        String text = text(reason, 500, Rule.REASON_REQUIRED);
        this.status = ReservationStatus.REJECTED;
        this.decidedBy = staffId;
        this.decidedAt = now;
        this.decisionComment = text;
        this.updatedAt = now;
    }

    /**
     * Cancels a reservation that is not yet lent. Only the requester may cancel unless
     * {@code onBehalf} (staff or a system rule) is set; staff must give a reason.
     */
    public void cancel(UUID actorId, boolean onBehalf, @Nullable String reason, Instant now) {
        if (!ReservationStatus.cancellable().contains(status)) {
            throw new ReservationRuleViolation(Rule.INVALID_STATE);
        }
        if (!onBehalf && !requesterId.equals(actorId)) {
            throw new ReservationRuleViolation(Rule.NOT_REQUESTER);
        }
        String text = onBehalf ? text(reason == null ? "" : reason, 200, Rule.REASON_REQUIRED)
                : optionalCancelReason(reason);
        this.status = ReservationStatus.CANCELLED;
        this.cancelledBy = actorId;
        this.cancelledAt = now;
        this.cancelReason = text;
        this.updatedAt = now;
    }

    /** Hands the item out. Allowed from the first to the last day of an approved period. */
    public void lend(UUID staffId, LocalDate today, Instant now) {
        require(ReservationStatus.APPROVED);
        if (today.isBefore(startDate) || today.isAfter(endDate)) {
            throw new ReservationRuleViolation(Rule.OUTSIDE_LENDING_PERIOD);
        }
        this.status = ReservationStatus.LENT;
        this.lentBy = staffId;
        this.lentAt = now;
        this.updatedAt = now;
    }

    /** Records the item's return, late or not. */
    public void returnItem(UUID staffId, Instant now) {
        require(ReservationStatus.LENT);
        this.status = ReservationStatus.RETURNED;
        this.returnedBy = staffId;
        this.returnedAt = now;
        this.updatedAt = now;
    }

    /** Lent out and past its last day. */
    public boolean isOverdue(LocalDate today) {
        return status == ReservationStatus.LENT && today.isAfter(endDate);
    }

    /** Whether the inclusive periods share at least one day. */
    public boolean overlaps(LocalDate otherStart, LocalDate otherEnd) {
        return !startDate.isAfter(otherEnd) && !endDate.isBefore(otherStart);
    }

    private void require(ReservationStatus expected) {
        if (status != expected) {
            throw new ReservationRuleViolation(Rule.INVALID_STATE);
        }
    }

    private void requireOtherThanRequester(UUID staffId) {
        if (requesterId.equals(staffId)) {
            throw new ReservationRuleViolation(Rule.SELF_DECISION);
        }
    }

    private static @Nullable String optionalText(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return text(value, 500, Rule.COMMENT_TOO_LONG);
    }

    private static @Nullable String optionalCancelReason(@Nullable String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return text(value, 200, Rule.COMMENT_TOO_LONG);
    }

    private static String text(String value, int max, Rule rule) {
        String normalized = Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
        if (normalized.isEmpty() || normalized.codePointCount(0, normalized.length()) > max
                || normalized.codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r')) {
            throw new ReservationRuleViolation(rule);
        }
        return normalized;
    }

    public UUID id() {
        return id;
    }

    public UUID assetId() {
        return assetId;
    }

    public UUID requesterId() {
        return requesterId;
    }

    public LocalDate startDate() {
        return startDate;
    }

    public LocalDate endDate() {
        return endDate;
    }

    public String purpose() {
        return purpose;
    }

    public ReservationStatus status() {
        return status;
    }

    public @Nullable UUID decidedBy() {
        return decidedBy;
    }

    public @Nullable Instant decidedAt() {
        return decidedAt;
    }

    public @Nullable String decisionComment() {
        return decisionComment;
    }

    public @Nullable UUID lentBy() {
        return lentBy;
    }

    public @Nullable Instant lentAt() {
        return lentAt;
    }

    public @Nullable UUID returnedBy() {
        return returnedBy;
    }

    public @Nullable Instant returnedAt() {
        return returnedAt;
    }

    public @Nullable UUID cancelledBy() {
        return cancelledBy;
    }

    public @Nullable Instant cancelledAt() {
        return cancelledAt;
    }

    public @Nullable String cancelReason() {
        return cancelReason;
    }

    public Instant createdAt() {
        return createdAt;
    }

    public long version() {
        return version;
    }
}
