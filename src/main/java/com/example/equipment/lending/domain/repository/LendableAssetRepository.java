package com.example.equipment.lending.domain.repository;

import com.example.equipment.lending.domain.model.LendableAsset;
import jakarta.persistence.LockModeType;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Lendable copies of ledger items. */
public interface LendableAssetRepository extends Repository<LendableAsset, UUID> {

    Optional<LendableAsset> findById(UUID assetId);

    LendableAsset save(LendableAsset asset);

    /** Locks the item row for the rest of the transaction; serializes conflict checks per item. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("select a from LendableAsset a where a.assetId = :assetId")
    Optional<LendableAsset> findForUpdate(@Param("assetId") UUID assetId);

    @Query("""
            select a from LendableAsset a
            where a.active = true
              and (:keyword = '' or lower(a.assetNumber) like concat('%', lower(:keyword), '%')
                   or lower(a.name) like concat('%', lower(:keyword), '%')
                   or lower(a.location) like concat('%', lower(:keyword), '%'))
              and (:category = '' or a.category = :category)
            order by a.category, a.assetNumber
            """)
    Page<LendableAsset> searchActive(@Param("keyword") String keyword, @Param("category") String category,
            Pageable pageable);

    @Query("select distinct a.category from LendableAsset a where a.active = true order by a.category")
    List<String> activeCategories();

    List<LendableAsset> findByAssetIdIn(Iterable<UUID> assetIds);
}
