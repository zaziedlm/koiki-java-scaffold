package com.example.equipment.lending.domain.repository;

import com.example.equipment.lending.domain.model.Reservation;
import com.example.equipment.lending.domain.model.ReservationStatus;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Reservations. */
public interface ReservationRepository extends Repository<Reservation, UUID> {

    Optional<Reservation> findById(UUID reservationId);

    Reservation save(Reservation reservation);

    /** Whether another reservation in {@code statuses} shares a day with the inclusive period. */
    @Query("""
            select count(r) > 0 from LendingReservation r
            where r.assetId = :assetId and r.id <> :excluded and r.status in :statuses
              and r.startDate <= :endDate and r.endDate >= :startDate
            """)
    boolean existsConflict(@Param("assetId") UUID assetId, @Param("excluded") UUID excluded,
            @Param("statuses") Collection<ReservationStatus> statuses, @Param("startDate") LocalDate startDate,
            @Param("endDate") LocalDate endDate);

    boolean existsByAssetIdAndStatus(UUID assetId, ReservationStatus status);

    List<Reservation> findByAssetIdAndStatusIn(UUID assetId, Collection<ReservationStatus> statuses);

    /** Upcoming and current periods of one item, for its availability list. */
    @Query("""
            select r from LendingReservation r
            where r.assetId = :assetId and r.status in :statuses and r.endDate >= :from
            order by r.startDate
            """)
    List<Reservation> findSchedule(@Param("assetId") UUID assetId,
            @Param("statuses") Collection<ReservationStatus> statuses, @Param("from") LocalDate from);

    @Query("select r from LendingReservation r where r.requesterId = :requesterId order by r.createdAt desc")
    Page<Reservation> findByRequester(@Param("requesterId") UUID requesterId, Pageable pageable);

    @Query("""
            select r from LendingReservation r
            where r.status in :statuses
            order by case r.status
                         when com.example.equipment.lending.domain.model.ReservationStatus.REQUESTED then 0
                         when com.example.equipment.lending.domain.model.ReservationStatus.APPROVED then 1
                         when com.example.equipment.lending.domain.model.ReservationStatus.LENT then 2
                         else 3 end,
                     r.startDate, r.createdAt
            """)
    Page<Reservation> findByStatuses(@Param("statuses") Collection<ReservationStatus> statuses, Pageable pageable);

    @Query("""
            select r from LendingReservation r
            where r.status = com.example.equipment.lending.domain.model.ReservationStatus.LENT and r.endDate < :today
            order by r.endDate, r.createdAt
            """)
    Page<Reservation> findOverdue(@Param("today") LocalDate today, Pageable pageable);

    /** Loans and today's approved periods of the given items, for their "today" status. */
    @Query("""
            select r from LendingReservation r
            where r.assetId in :assetIds
              and (r.status = com.example.equipment.lending.domain.model.ReservationStatus.LENT
                   or (r.status = com.example.equipment.lending.domain.model.ReservationStatus.APPROVED
                       and r.startDate <= :today and r.endDate >= :today))
            """)
    List<Reservation> findCurrent(@Param("assetIds") Collection<UUID> assetIds, @Param("today") LocalDate today);

    long countByStatus(ReservationStatus status);

    @Query("""
            select count(r) from LendingReservation r
            where r.status = com.example.equipment.lending.domain.model.ReservationStatus.LENT and r.endDate < :today
            """)
    long countOverdue(@Param("today") LocalDate today);

    @Query("""
            select count(r) from LendingReservation r
            where r.status = com.example.equipment.lending.domain.model.ReservationStatus.APPROVED
              and r.startDate <= :today and r.endDate >= :today
            """)
    long countReadyToLend(@Param("today") LocalDate today);

    @Query("""
            select count(r) from LendingReservation r
            where r.requesterId = :requesterId and r.status in :statuses
            """)
    long countByRequesterAndStatuses(@Param("requesterId") UUID requesterId,
            @Param("statuses") Collection<ReservationStatus> statuses);
}
