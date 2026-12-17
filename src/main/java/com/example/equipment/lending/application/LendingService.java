package com.example.equipment.lending.application;

import static com.example.equipment.lending.domain.model.ReservationRuleViolation.Rule;

import com.example.equipment.CurrentUser;
import com.example.equipment.lending.domain.model.LendableAsset;
import com.example.equipment.lending.domain.model.Reservation;
import com.example.equipment.lending.domain.model.ReservationRuleViolation;
import com.example.equipment.lending.domain.model.ReservationStatus;
import com.example.equipment.lending.domain.repository.LendableAssetRepository;
import com.example.equipment.lending.domain.repository.ReservationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.EnumSet;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;
import org.jspecify.annotations.Nullable;
import org.koikifw.audit.AuditActor;
import org.koikifw.audit.AuditEvent;
import org.koikifw.audit.AuditResult;
import org.koikifw.audit.BusinessAuditRecorder;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Reservation commands. The Domain Model decides each transition; this class supplies the actor,
 * today's date, the per-item lock and the conflict checks that need other reservations, and
 * records the business audit.
 */
@Service
@Transactional
public class LendingService {

    private final ReservationRepository reservations;
    private final LendableAssetRepository assets;
    private final BusinessAuditRecorder audit;
    private final Clock clock;

    public LendingService(ReservationRepository reservations, LendableAssetRepository assets,
            BusinessAuditRecorder audit, Clock clock) {
        this.reservations = reservations;
        this.assets = assets;
        this.audit = audit;
        this.clock = clock;
    }

    /** A user asks for one item for an inclusive period. */
    @PreAuthorize("hasAuthority('LENDING:REQUEST')")
    public UUID request(UUID assetId, LocalDate startDate, LocalDate endDate, String purpose) {
        UUID requester = CurrentUser.id();
        try {
            LendableAsset asset = lockAvailable(assetId);
            Reservation reservation = Reservation.request(asset.assetId(), requester, startDate, endDate, purpose,
                    LocalDate.now(clock), clock.instant());
            requireNoConflict(reservation, ReservationStatus.holding());
            reservations.save(reservation);
            record("REQUEST", reservation);
            return reservation.id();
        } catch (ReservationRuleViolation violation) {
            throw LendingOperationException.from(violation);
        }
    }

    /** The requester withdraws a reservation that is not lent yet. */
    @PreAuthorize("hasAuthority('LENDING:REQUEST')")
    public void cancelOwn(UUID reservationId, @Nullable String reason, long expectedVersion) {
        UUID actor = CurrentUser.id();
        change(reservationId, expectedVersion, "CANCEL",
                reservation -> reservation.cancel(actor, false, reason, clock.instant()));
    }

    @PreAuthorize("hasAuthority('LENDING:PROCESS')")
    public void approve(UUID reservationId, @Nullable String comment, long expectedVersion) {
        UUID staff = CurrentUser.id();
        change(reservationId, expectedVersion, "APPROVE", reservation -> {
            lockAvailable(reservation.assetId());
            // Requests may overlap only until one of them is approved.
            requireNoConflict(reservation, EnumSet.of(ReservationStatus.APPROVED, ReservationStatus.LENT));
            reservation.approve(staff, comment, clock.instant());
        });
    }

    @PreAuthorize("hasAuthority('LENDING:PROCESS')")
    public void reject(UUID reservationId, String reason, long expectedVersion) {
        UUID staff = CurrentUser.id();
        change(reservationId, expectedVersion, "REJECT",
                reservation -> reservation.reject(staff, reason, clock.instant()));
    }

    @PreAuthorize("hasAuthority('LENDING:PROCESS')")
    public void cancelByStaff(UUID reservationId, String reason, long expectedVersion) {
        UUID staff = CurrentUser.id();
        change(reservationId, expectedVersion, "CANCEL",
                reservation -> reservation.cancel(staff, true, reason, clock.instant()));
    }

    @PreAuthorize("hasAuthority('LENDING:PROCESS')")
    public void lend(UUID reservationId, long expectedVersion) {
        UUID staff = CurrentUser.id();
        change(reservationId, expectedVersion, "LEND", reservation -> {
            if (reservation.status() != ReservationStatus.APPROVED) {
                throw new ReservationRuleViolation(Rule.INVALID_STATE);
            }
            lockAvailable(reservation.assetId());
            // An overdue loan of an earlier reservation still has the item.
            if (reservations.existsByAssetIdAndStatus(reservation.assetId(), ReservationStatus.LENT)) {
                throw new ReservationRuleViolation(Rule.ASSET_ALREADY_LENT);
            }
            reservation.lend(staff, LocalDate.now(clock), clock.instant());
        });
    }

    @PreAuthorize("hasAuthority('LENDING:PROCESS')")
    public void returnItem(UUID reservationId, long expectedVersion) {
        UUID staff = CurrentUser.id();
        change(reservationId, expectedVersion, "RETURN", reservation -> reservation.returnItem(staff, clock.instant()));
    }

    private void change(UUID reservationId, long expectedVersion, String action, Consumer<Reservation> transition) {
        Reservation reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new LendingOperationException(LendingFailure.NOT_FOUND));
        if (reservation.version() != expectedVersion) {
            throw new LendingOperationException(LendingFailure.CONCURRENT_MODIFICATION);
        }
        try {
            transition.accept(reservation);
        } catch (ReservationRuleViolation violation) {
            throw LendingOperationException.from(violation);
        }
        record(action, reservation);
    }

    private LendableAsset lockAvailable(UUID assetId) {
        LendableAsset asset = assets.findForUpdate(assetId)
                .orElseThrow(() -> new ReservationRuleViolation(Rule.ASSET_UNAVAILABLE));
        if (!asset.active()) {
            throw new ReservationRuleViolation(Rule.ASSET_UNAVAILABLE);
        }
        return asset;
    }

    private void requireNoConflict(Reservation reservation, Set<ReservationStatus> statuses) {
        if (reservations.existsConflict(reservation.assetId(), reservation.id(), statuses, reservation.startDate(),
                reservation.endDate())) {
            throw new ReservationRuleViolation(Rule.PERIOD_CONFLICT);
        }
    }

    private void record(String action, Reservation reservation) {
        audit.record(AuditEvent.of("LENDING", AuditActor.user(CurrentUser.id().toString()), action,
                        AuditResult.SUCCESS)
                .withSubject(reservation.requesterId().toString())
                .withResource("RESERVATION", reservation.id().toString()));
    }
}
