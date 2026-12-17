package com.example.equipment.lending.application;

import com.example.equipment.CurrentUser;
import com.example.equipment.lending.domain.model.LendableAsset;
import com.example.equipment.lending.domain.model.Reservation;
import com.example.equipment.lending.domain.model.ReservationStatus;
import com.example.equipment.lending.domain.repository.LendableAssetRepository;
import com.example.equipment.lending.domain.repository.ReservationRepository;
import java.time.Clock;
import java.time.Instant;
import java.util.UUID;
import org.koikifw.audit.AuditActor;
import org.koikifw.audit.AuditEvent;
import org.koikifw.audit.AuditResult;
import org.koikifw.audit.BusinessAuditRecorder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Keeps the lending copy of the ledger in step with asset events. Runs synchronously in the
 * ledger's transaction, so both sides commit or roll back together. Authorization was already
 * enforced by the ledger Use Case that published the event.
 */
@Service
@Transactional
public class AssetCatalogSync {

    static final String RETIRED_REASON = "備品の廃棄により取り消されました。";

    private final LendableAssetRepository assets;
    private final ReservationRepository reservations;
    private final BusinessAuditRecorder audit;
    private final Clock clock;

    public AssetCatalogSync(LendableAssetRepository assets, ReservationRepository reservations,
            BusinessAuditRecorder audit, Clock clock) {
        this.assets = assets;
        this.reservations = reservations;
        this.audit = audit;
        this.clock = clock;
    }

    /** Adds or refreshes the lendable copy of a ledger item. */
    public void describe(UUID assetId, String assetNumber, String name, String category, String location) {
        Instant now = clock.instant();
        assets.findById(assetId).ifPresentOrElse(
                asset -> asset.describe(assetNumber, name, category, location, now),
                () -> assets.save(new LendableAsset(assetId, assetNumber, name, category, location, now)));
    }

    /**
     * Prepares for the item leaving service: refuses while it is lent out (veto by
     * {@link IllegalStateException}), otherwise cancels its open reservations and withdraws it.
     */
    public void retire(UUID assetId) {
        LendableAsset asset = assets.findForUpdate(assetId).orElse(null);
        if (asset == null) {
            return;
        }
        if (reservations.existsByAssetIdAndStatus(assetId, ReservationStatus.LENT)) {
            throw new IllegalStateException("The item is lent out and cannot be retired.");
        }
        Instant now = clock.instant();
        UUID actor = CurrentUser.id();
        for (Reservation reservation : reservations.findByAssetIdAndStatusIn(assetId,
                ReservationStatus.cancellable())) {
            reservation.cancel(actor, true, RETIRED_REASON, now);
            audit.record(AuditEvent.of("LENDING", AuditActor.user(actor.toString()), "CANCEL", AuditResult.SUCCESS)
                    .withSubject(reservation.requesterId().toString())
                    .withResource("RESERVATION", reservation.id().toString())
                    .withReason("ASSET_RETIRED"));
        }
        asset.withdraw(now);
    }
}
