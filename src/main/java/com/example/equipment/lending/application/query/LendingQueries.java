package com.example.equipment.lending.application.query;

import com.example.equipment.CurrentUser;
import com.example.equipment.Permissions;
import com.example.equipment.lending.application.LendingFailure;
import com.example.equipment.lending.application.LendingOperationException;
import com.example.equipment.lending.application.query.LendingViews.Actions;
import com.example.equipment.lending.application.query.LendingViews.AssetAvailability;
import com.example.equipment.lending.application.query.LendingViews.Dashboard;
import com.example.equipment.lending.application.query.LendingViews.LendableAssetView;
import com.example.equipment.lending.application.query.LendingViews.ManageFilter;
import com.example.equipment.lending.application.query.LendingViews.ReservationView;
import com.example.equipment.lending.application.query.LendingViews.ScheduleEntry;
import com.example.equipment.lending.domain.model.LendableAsset;
import com.example.equipment.lending.domain.model.Reservation;
import com.example.equipment.lending.domain.model.ReservationStatus;
import com.example.equipment.lending.domain.repository.LendableAssetRepository;
import com.example.equipment.lending.domain.repository.ReservationRepository;
import java.time.Clock;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;
import org.jspecify.annotations.Nullable;
import org.koikifw.identity.FrameworkUserId;
import org.koikifw.identity.IdentityQuery;
import org.koikifw.identity.IdentityUser;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/** Read side of the lending screens; converts Domain Models to views inside the transaction. */
@Service
@Transactional(readOnly = true)
public class LendingQueries {

    static final int PAGE_SIZE = 20;
    private static final String UNKNOWN_USER = "（不明な利用者）";

    private final LendableAssetRepository assets;
    private final ReservationRepository reservations;
    private final IdentityQuery identityQuery;
    private final Clock clock;

    public LendingQueries(LendableAssetRepository assets, ReservationRepository reservations,
            IdentityQuery identityQuery, Clock clock) {
        this.assets = assets;
        this.reservations = reservations;
        this.identityQuery = identityQuery;
        this.clock = clock;
    }

    @PreAuthorize("hasAnyAuthority('LENDING:REQUEST', 'LENDING:PROCESS')")
    public Page<LendableAssetView> searchAssets(String keyword, String category, int page) {
        Page<LendableAsset> found = assets.searchActive(keyword.strip(), category.strip(), pageable(page));
        LocalDate today = today();
        Map<UUID, List<Reservation>> current = reservations
                .findCurrent(found.map(LendableAsset::assetId).getContent(), today).stream()
                .collect(Collectors.groupingBy(Reservation::assetId));
        return found.map(asset -> assetView(asset, current.getOrDefault(asset.assetId(), List.of()), today));
    }

    @PreAuthorize("hasAnyAuthority('LENDING:REQUEST', 'LENDING:PROCESS')")
    public List<String> categories() {
        return assets.activeCategories();
    }

    @PreAuthorize("hasAnyAuthority('LENDING:REQUEST', 'LENDING:PROCESS')")
    public AssetAvailability availability(UUID assetId) {
        LendableAsset asset = assets.findById(assetId)
                .orElseThrow(() -> new LendingOperationException(LendingFailure.NOT_FOUND));
        LocalDate today = today();
        UUID viewer = CurrentUser.id();
        boolean staff = CurrentUser.has(Permissions.LENDING_PROCESS);
        // Overdue loans end before today but still hold the item, so add current loans to the schedule.
        List<Reservation> current = reservations.findCurrent(List.of(assetId), today);
        Map<UUID, Reservation> merged = new LinkedHashMap<>();
        current.stream().filter(r -> r.status() == ReservationStatus.LENT).forEach(r -> merged.put(r.id(), r));
        reservations.findSchedule(assetId, ReservationStatus.holding(), today).forEach(r -> merged.putIfAbsent(r.id(), r));
        List<Reservation> all = merged.values().stream().sorted(Comparator.comparing(Reservation::startDate)).toList();
        Map<UUID, String> emails = staff
                ? emails(all.stream().map(Reservation::requesterId).collect(Collectors.toSet())) : Map.of();
        List<ScheduleEntry> entries = all.stream().map(r -> {
            boolean mine = r.requesterId().equals(viewer);
            String who = staff ? emails.getOrDefault(r.requesterId(), UNKNOWN_USER) : (mine ? "自分" : null);
            return new ScheduleEntry(r.id(), r.startDate(), r.endDate(), r.status().name(), label(r.status()),
                    r.isOverdue(today), who, mine);
        }).toList();
        return new AssetAvailability(assetView(asset, current, today), entries);
    }

    @PreAuthorize("hasAuthority('LENDING:REQUEST')")
    public Page<ReservationView> myReservations(int page) {
        return views(reservations.findByRequester(CurrentUser.id(), pageable(page)));
    }

    @PreAuthorize("hasAuthority('LENDING:PROCESS')")
    public Page<ReservationView> manage(ManageFilter filter, int page) {
        Pageable pageable = pageable(page);
        Page<Reservation> found = switch (filter) {
            case OPEN -> reservations.findByStatuses(ReservationStatus.holding(), pageable);
            case REQUESTED -> reservations.findByStatuses(EnumSet.of(ReservationStatus.REQUESTED), pageable);
            case APPROVED -> reservations.findByStatuses(EnumSet.of(ReservationStatus.APPROVED), pageable);
            case LENT -> reservations.findByStatuses(EnumSet.of(ReservationStatus.LENT), pageable);
            case OVERDUE -> reservations.findOverdue(today(), pageable);
            case CLOSED -> reservations.findByStatuses(EnumSet.of(ReservationStatus.REJECTED,
                    ReservationStatus.CANCELLED, ReservationStatus.RETURNED), pageable);
            case ALL -> reservations.findByStatuses(EnumSet.allOf(ReservationStatus.class), pageable);
        };
        return views(found);
    }

    /** One reservation, visible to its requester and to staff. */
    @PreAuthorize("hasAnyAuthority('LENDING:REQUEST', 'LENDING:PROCESS')")
    public ReservationView reservation(UUID reservationId) {
        Reservation reservation = reservations.findById(reservationId)
                .orElseThrow(() -> new LendingOperationException(LendingFailure.NOT_FOUND));
        if (!reservation.requesterId().equals(CurrentUser.id()) && !CurrentUser.has(Permissions.LENDING_PROCESS)) {
            throw new AccessDeniedException("Only the requester and staff may view a reservation.");
        }
        return views(List.of(reservation)).getFirst();
    }

    /** Counts for the home screen, limited to what the viewer's permissions cover. */
    public Dashboard dashboard() {
        boolean canRequest = CurrentUser.has(Permissions.LENDING_REQUEST);
        boolean canProcess = CurrentUser.has(Permissions.LENDING_PROCESS);
        LocalDate today = today();
        UUID me = CurrentUser.id();
        long myOpen = canRequest ? reservations.countByRequesterAndStatuses(me,
                EnumSet.of(ReservationStatus.REQUESTED, ReservationStatus.APPROVED)) : 0;
        long myLent = canRequest ? reservations.countByRequesterAndStatuses(me, EnumSet.of(ReservationStatus.LENT)) : 0;
        List<ReservationView> recent = canRequest
                ? views(reservations.findByRequester(me, PageRequest.of(0, 5))).getContent() : List.of();
        return new Dashboard(canRequest, canProcess, myOpen, myLent,
                canProcess ? reservations.countByStatus(ReservationStatus.REQUESTED) : 0,
                canProcess ? reservations.countReadyToLend(today) : 0,
                canProcess ? reservations.countByStatus(ReservationStatus.LENT) : 0,
                canProcess ? reservations.countOverdue(today) : 0,
                recent);
    }

    private Page<ReservationView> views(Page<Reservation> page) {
        return new PageImpl<>(views(page.getContent()), page.getPageable(), page.getTotalElements());
    }

    private List<ReservationView> views(List<Reservation> list) {
        LocalDate today = today();
        UUID viewer = CurrentUser.id();
        boolean staff = CurrentUser.has(Permissions.LENDING_PROCESS);
        Map<UUID, LendableAsset> assetsById = assets.findByAssetIdIn(
                        list.stream().map(Reservation::assetId).collect(Collectors.toSet())).stream()
                .collect(Collectors.toMap(LendableAsset::assetId, Function.identity()));
        Set<UUID> people = new HashSet<>();
        for (Reservation r : list) {
            people.add(r.requesterId());
            addIfPresent(people, r.decidedBy());
            addIfPresent(people, r.lentBy());
            addIfPresent(people, r.returnedBy());
        }
        Map<UUID, String> emails = emails(people);
        return list.stream().map(r -> {
            LendableAsset asset = Objects.requireNonNull(assetsById.get(r.assetId()), "asset");
            boolean mine = r.requesterId().equals(viewer);
            ReservationStatus status = r.status();
            Actions actions = new Actions(
                    mine && ReservationStatus.cancellable().contains(status),
                    staff && !mine && status == ReservationStatus.REQUESTED,
                    staff && !mine && status == ReservationStatus.REQUESTED,
                    staff && status == ReservationStatus.APPROVED
                            && !today.isBefore(r.startDate()) && !today.isAfter(r.endDate()),
                    staff && status == ReservationStatus.LENT,
                    staff && ReservationStatus.cancellable().contains(status));
            return new ReservationView(r.id(), r.assetId(), asset.assetNumber(), asset.name(),
                    emails.getOrDefault(r.requesterId(), UNKNOWN_USER), r.startDate(), r.endDate(), r.purpose(),
                    status.name(), label(status), r.isOverdue(today), email(emails, r.decidedBy()), r.decidedAt(),
                    r.decisionComment(), email(emails, r.lentBy()), r.lentAt(), email(emails, r.returnedBy()),
                    r.returnedAt(), r.cancelledAt(), r.cancelReason(), r.createdAt(), r.version(), mine, actions);
        }).toList();
    }

    private LendableAssetView assetView(LendableAsset asset, List<Reservation> current, LocalDate today) {
        String todayStatus;
        String todayLabel;
        if (!asset.active()) {
            todayStatus = "RETIRED";
            todayLabel = "貸出終了";
        } else if (current.stream().anyMatch(r -> r.status() == ReservationStatus.LENT)) {
            boolean overdue = current.stream().anyMatch(r -> r.isOverdue(today));
            todayStatus = overdue ? "overdue" : "LENT";
            todayLabel = overdue ? "貸出中（延滞）" : "貸出中";
        } else if (current.stream().anyMatch(r -> r.status() == ReservationStatus.APPROVED)) {
            todayStatus = "APPROVED";
            todayLabel = "本日予約あり";
        } else {
            todayStatus = "AVAILABLE";
            todayLabel = "本日貸出可";
        }
        return new LendableAssetView(asset.assetId(), asset.assetNumber(), asset.name(), asset.category(),
                asset.location(), asset.active(), todayStatus, todayLabel);
    }

    private Map<UUID, String> emails(Set<UUID> userIds) {
        Map<UUID, String> result = new HashMap<>();
        for (UUID id : userIds) {
            identityQuery.findById(FrameworkUserId.parse(id.toString()))
                    .map(IdentityUser::email)
                    .ifPresent(email -> result.put(id, email));
        }
        return result;
    }

    private static @Nullable String email(Map<UUID, String> emails, @Nullable UUID userId) {
        return userId == null ? null : emails.getOrDefault(userId, UNKNOWN_USER);
    }

    private static void addIfPresent(Set<UUID> people, @Nullable UUID userId) {
        if (userId != null) {
            people.add(userId);
        }
    }

    private static String label(ReservationStatus status) {
        return switch (status) {
            case REQUESTED -> "申請中";
            case APPROVED -> "承認済み";
            case REJECTED -> "却下";
            case CANCELLED -> "取消";
            case LENT -> "貸出中";
            case RETURNED -> "返却済み";
        };
    }

    private LocalDate today() {
        return LocalDate.now(clock);
    }

    private static Pageable pageable(int page) {
        return PageRequest.of(Math.max(page, 0), PAGE_SIZE);
    }
}
