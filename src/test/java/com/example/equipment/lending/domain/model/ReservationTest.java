package com.example.equipment.lending.domain.model;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.example.equipment.lending.domain.model.ReservationRuleViolation.Rule;
import java.time.Instant;
import java.time.LocalDate;
import java.util.UUID;
import org.assertj.core.api.ThrowableAssert.ThrowingCallable;
import org.junit.jupiter.api.Test;

class ReservationTest {

    private static final LocalDate TODAY = LocalDate.of(2026, 12, 17);
    private static final Instant NOW = Instant.parse("2026-12-17T01:00:00Z");
    private final UUID asset = UUID.randomUUID();
    private final UUID requester = UUID.randomUUID();
    private final UUID staff = UUID.randomUUID();

    @Test
    void requestChecksThePeriodAgainstToday() {
        violates(() -> request(TODAY.plusDays(2), TODAY.plusDays(1)), Rule.PERIOD_REVERSED);
        violates(() -> request(TODAY.minusDays(1), TODAY), Rule.START_IN_PAST);
        violates(() -> request(TODAY.plusDays(91), TODAY.plusDays(91)), Rule.START_TOO_FAR_AHEAD);
        violates(() -> request(TODAY, TODAY.plusDays(14)), Rule.PERIOD_TOO_LONG);
        violates(() -> Reservation.request(asset, requester, TODAY, TODAY, "  ", TODAY, NOW), Rule.PURPOSE_INVALID);
        violates(() -> Reservation.request(asset, requester, TODAY, TODAY, "x".repeat(201), TODAY, NOW),
                Rule.PURPOSE_INVALID);

        assertThat(request(TODAY, TODAY.plusDays(13)).status()).isEqualTo(ReservationStatus.REQUESTED);
        assertThat(request(TODAY.plusDays(90), TODAY.plusDays(90)).purpose()).isEqualTo("会議");
    }

    @Test
    void walksTheWholeLifeCycle() {
        Reservation reservation = request(TODAY, TODAY.plusDays(2));
        reservation.approve(staff, "  ", NOW);
        assertThat(reservation.status()).isEqualTo(ReservationStatus.APPROVED);
        assertThat(reservation.decidedBy()).isEqualTo(staff);
        assertThat(reservation.decisionComment()).isNull();

        reservation.lend(staff, TODAY.plusDays(1), NOW);
        assertThat(reservation.status()).isEqualTo(ReservationStatus.LENT);
        assertThat(reservation.isOverdue(TODAY.plusDays(2))).isFalse();
        assertThat(reservation.isOverdue(TODAY.plusDays(3))).isTrue();
        violates(() -> reservation.cancel(requester, false, null, NOW), Rule.INVALID_STATE);

        reservation.returnItem(staff, NOW);
        assertThat(reservation.status()).isEqualTo(ReservationStatus.RETURNED);
        assertThat(reservation.isOverdue(TODAY.plusDays(3))).isFalse();
        violates(() -> reservation.returnItem(staff, NOW), Rule.INVALID_STATE);
    }

    @Test
    void requesterMayNotDecideTheirOwnReservation() {
        Reservation reservation = request(TODAY, TODAY);
        violates(() -> reservation.approve(requester, null, NOW), Rule.SELF_DECISION);
        violates(() -> reservation.reject(requester, "理由", NOW), Rule.SELF_DECISION);
        assertThat(reservation.status()).isEqualTo(ReservationStatus.REQUESTED);
    }

    @Test
    void rejectionNeedsAReason() {
        Reservation reservation = request(TODAY, TODAY);
        violates(() -> reservation.reject(staff, " ", NOW), Rule.REASON_REQUIRED);
        reservation.reject(staff, "在庫点検中のため", NOW);
        assertThat(reservation.status()).isEqualTo(ReservationStatus.REJECTED);
        violates(() -> reservation.approve(staff, null, NOW), Rule.INVALID_STATE);
    }

    @Test
    void onlyTheRequesterCancelsUnlessStaffGivesAReason() {
        Reservation own = request(TODAY, TODAY);
        violates(() -> own.cancel(staff, false, null, NOW), Rule.NOT_REQUESTER);
        own.cancel(requester, false, null, NOW);
        assertThat(own.status()).isEqualTo(ReservationStatus.CANCELLED);
        assertThat(own.cancelledBy()).isEqualTo(requester);

        Reservation approved = request(TODAY, TODAY);
        approved.approve(staff, null, NOW);
        violates(() -> approved.cancel(staff, true, null, NOW), Rule.REASON_REQUIRED);
        approved.cancel(staff, true, "故障のため", NOW);
        assertThat(approved.cancelReason()).isEqualTo("故障のため");
    }

    @Test
    void lendsOnlyWithinTheApprovedPeriod() {
        Reservation requested = request(TODAY.plusDays(1), TODAY.plusDays(2));
        violates(() -> requested.lend(staff, TODAY.plusDays(1), NOW), Rule.INVALID_STATE);
        requested.approve(staff, null, NOW);
        violates(() -> requested.lend(staff, TODAY, NOW), Rule.OUTSIDE_LENDING_PERIOD);
        violates(() -> requested.lend(staff, TODAY.plusDays(3), NOW), Rule.OUTSIDE_LENDING_PERIOD);
        requested.lend(staff, TODAY.plusDays(2), NOW);
        assertThat(requested.lentBy()).isEqualTo(staff);
    }

    @Test
    void overlapUsesInclusiveDays() {
        Reservation reservation = request(TODAY.plusDays(2), TODAY.plusDays(4));
        assertThat(reservation.overlaps(TODAY, TODAY.plusDays(2))).isTrue();
        assertThat(reservation.overlaps(TODAY.plusDays(4), TODAY.plusDays(6))).isTrue();
        assertThat(reservation.overlaps(TODAY.plusDays(3), TODAY.plusDays(3))).isTrue();
        assertThat(reservation.overlaps(TODAY, TODAY.plusDays(1))).isFalse();
        assertThat(reservation.overlaps(TODAY.plusDays(5), TODAY.plusDays(6))).isFalse();
    }

    private Reservation request(LocalDate start, LocalDate end) {
        return Reservation.request(asset, requester, start, end, "会議", TODAY, NOW);
    }

    private static void violates(ThrowingCallable call, Rule rule) {
        assertThatThrownBy(call).isInstanceOfSatisfying(ReservationRuleViolation.class,
                violation -> assertThat(violation.rule()).isEqualTo(rule));
    }
}
