package com.example.equipment.asset.application;

import com.example.equipment.CurrentUser;
import com.example.equipment.asset.adapter.outbound.persistence.AssetItemEntity;
import com.example.equipment.asset.adapter.outbound.persistence.AssetItemRepository;
import com.example.equipment.asset.application.AssetViews.AssetDetail;
import com.example.equipment.asset.application.AssetViews.AssetInput;
import com.example.equipment.asset.application.AssetViews.AssetSummary;
import com.example.equipment.asset.domain.event.AssetRegistered;
import com.example.equipment.asset.domain.event.AssetRetiring;
import com.example.equipment.asset.domain.event.AssetUpdated;
import java.text.Normalizer;
import java.time.Clock;
import java.util.Locale;
import java.util.UUID;
import java.util.regex.Pattern;
import org.jspecify.annotations.Nullable;
import org.koikifw.audit.AuditActor;
import org.koikifw.audit.AuditEvent;
import org.koikifw.audit.AuditResult;
import org.koikifw.audit.BusinessAuditRecorder;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * 備品台帳 Use Cases. Every change publishes an {@code asset.domain.event} record in the same
 * transaction so that other modules keep their own copy without reading this module's tables.
 */
@Service
@Transactional
@PreAuthorize("hasAuthority('EQUIPMENT:MANAGE')")
public class AssetLedger {

    static final int PAGE_SIZE = 20;
    private static final Pattern ASSET_NUMBER = Pattern.compile("[A-Z0-9][A-Z0-9-]{0,29}");

    private final AssetItemRepository items;
    private final ApplicationEventPublisher events;
    private final BusinessAuditRecorder audit;
    private final Clock clock;

    public AssetLedger(AssetItemRepository items, ApplicationEventPublisher events, BusinessAuditRecorder audit,
            Clock clock) {
        this.items = items;
        this.events = events;
        this.audit = audit;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public Page<AssetSummary> search(String keyword, String categoryCode, boolean includeRetired, int page) {
        String category = AssetCategory.fromCode(categoryCode).map(AssetCategory::code).orElse("");
        return items.search(keyword.strip(), category, includeRetired, PageRequest.of(Math.max(page, 0), PAGE_SIZE))
                .map(item -> new AssetSummary(item.assetId(), item.assetNumber(), item.name(),
                        label(item.category()), item.location(), item.retired()));
    }

    @Transactional(readOnly = true)
    public AssetDetail find(UUID assetId) {
        AssetItemEntity item = require(assetId);
        return new AssetDetail(item.assetId(), item.assetNumber(), item.name(), item.category(),
                label(item.category()), item.location(), item.note(), item.retired(), item.retiredAt(),
                item.createdAt(), item.updatedAt(), item.version());
    }

    public UUID register(String assetNumber, AssetInput input) {
        String number = Normalizer.normalize(assetNumber.strip(), Normalizer.Form.NFKC).toUpperCase(Locale.ROOT);
        if (!ASSET_NUMBER.matcher(number).matches()) {
            throw new AssetOperationException(AssetFailure.INVALID_INPUT);
        }
        Valid valid = validate(input);
        if (items.existsByAssetNumber(number)) {
            throw new AssetOperationException(AssetFailure.DUPLICATE_ASSET_NUMBER);
        }
        UUID id = UUID.randomUUID();
        try {
            items.saveAndFlush(new AssetItemEntity(id, number, valid.name(), valid.category().code(),
                    valid.location(), valid.note(), clock.instant()));
        } catch (DataIntegrityViolationException exception) {
            // A concurrent registration won the unique asset number.
            throw new AssetOperationException(AssetFailure.DUPLICATE_ASSET_NUMBER);
        }
        events.publishEvent(new AssetRegistered(id, number, valid.name(), valid.category().label(),
                valid.location()));
        record("REGISTER", id);
        return id;
    }

    public void update(UUID assetId, AssetInput input, long expectedVersion) {
        Valid valid = validate(input);
        AssetItemEntity item = requireCurrent(assetId, expectedVersion);
        item.describe(valid.name(), valid.category().code(), valid.location(), valid.note(), clock.instant());
        events.publishEvent(new AssetUpdated(assetId, item.assetNumber(), valid.name(), valid.category().label(),
                valid.location()));
        record("UPDATE", assetId);
    }

    /** Retires the item. Listeners may veto (see {@link AssetRetiring}). */
    public void retire(UUID assetId, long expectedVersion) {
        AssetItemEntity item = requireCurrent(assetId, expectedVersion);
        try {
            events.publishEvent(new AssetRetiring(assetId));
        } catch (IllegalStateException veto) {
            var failure = new AssetOperationException(AssetFailure.RETIRE_BLOCKED);
            failure.initCause(veto);
            throw failure;
        }
        item.retire(clock.instant());
        record("RETIRE", assetId);
    }

    private AssetItemEntity requireCurrent(UUID assetId, long expectedVersion) {
        AssetItemEntity item = require(assetId);
        if (item.version() != expectedVersion) {
            throw new AssetOperationException(AssetFailure.CONCURRENT_MODIFICATION);
        }
        if (item.retired()) {
            throw new AssetOperationException(AssetFailure.ALREADY_RETIRED);
        }
        return item;
    }

    private AssetItemEntity require(UUID assetId) {
        return items.findById(assetId).orElseThrow(() -> new AssetOperationException(AssetFailure.NOT_FOUND));
    }

    private void record(String action, UUID assetId) {
        audit.record(AuditEvent.of("ASSET", AuditActor.user(CurrentUser.id().toString()), action,
                AuditResult.SUCCESS).withResource("ASSET", assetId.toString()));
    }

    private static String label(String categoryCode) {
        return AssetCategory.fromCode(categoryCode).map(AssetCategory::label).orElse(categoryCode);
    }

    private static Valid validate(AssetInput input) {
        String name = text(input.name(), 100);
        String location = text(input.location(), 100);
        AssetCategory category = AssetCategory.fromCode(input.categoryCode())
                .orElseThrow(() -> new AssetOperationException(AssetFailure.INVALID_INPUT));
        String rawNote = input.note();
        String note = rawNote == null || rawNote.isBlank() ? null : text(rawNote, 500);
        return new Valid(name, category, location, note);
    }

    private static String text(String value, int max) {
        String normalized = Normalizer.normalize(value.strip(), Normalizer.Form.NFC);
        if (normalized.isEmpty() || normalized.codePointCount(0, normalized.length()) > max
                || normalized.codePoints().anyMatch(c -> Character.isISOControl(c) && c != '\n' && c != '\r')) {
            throw new AssetOperationException(AssetFailure.INVALID_INPUT);
        }
        return normalized;
    }

    private record Valid(String name, AssetCategory category, String location, @Nullable String note) {
    }
}
