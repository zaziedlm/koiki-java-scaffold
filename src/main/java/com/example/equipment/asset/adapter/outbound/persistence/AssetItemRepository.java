package com.example.equipment.asset.adapter.outbound.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Ledger rows; used only by the asset Use Cases. */
public interface AssetItemRepository extends JpaRepository<AssetItemEntity, UUID> {

    boolean existsByAssetNumber(String assetNumber);

    @Query("""
            select a from AssetItem a
            where (:keyword = '' or lower(a.assetNumber) like concat('%', lower(:keyword), '%')
                   or lower(a.name) like concat('%', lower(:keyword), '%')
                   or lower(a.location) like concat('%', lower(:keyword), '%'))
              and (:category = '' or a.category = :category)
              and (:includeRetired = true or a.status = 'ACTIVE')
            order by a.assetNumber
            """)
    Page<AssetItemEntity> search(@Param("keyword") String keyword, @Param("category") String category,
            @Param("includeRetired") boolean includeRetired, Pageable pageable);
}
