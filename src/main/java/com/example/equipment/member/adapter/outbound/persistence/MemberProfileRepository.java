package com.example.equipment.member.adapter.outbound.persistence;

import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

/** Member profiles; used only by the member Use Cases. */
public interface MemberProfileRepository extends JpaRepository<MemberProfileEntity, UUID> {

    @Query("""
            select m from MemberProfile m
            where :keyword = ''
               or lower(m.displayName) like concat('%', lower(:keyword), '%')
               or lower(m.email) like concat('%', lower(:keyword), '%')
            order by m.displayName, m.email
            """)
    Page<MemberProfileEntity> search(@Param("keyword") String keyword, Pageable pageable);
}
