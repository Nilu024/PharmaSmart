package com.pharmasmart.repository;

import java.util.List;

import com.pharmasmart.entity.AuditLog;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.Repository;
import org.springframework.data.repository.query.Param;

/** Deliberately NOT a JpaRepository: only insert and read operations exist, so no code path can update or delete audit rows. */
public interface AuditLogRepository extends Repository<AuditLog, Long> {

    AuditLog save(AuditLog log);

    @Query(value = "select a from AuditLog a left join fetch a.user where (:action = '' or a.action = :action) and (:entity = '' or a.entityName = :entity) order by a.id desc",
            countQuery = "select count(a) from AuditLog a where (:action = '' or a.action = :action) and (:entity = '' or a.entityName = :entity)")
    Page<AuditLog> search(@Param("action") String action, @Param("entity") String entity, Pageable p);

    @Query("select a from AuditLog a left join fetch a.user where a.entityName = :entity and a.entityId = :id order by a.id desc")
    List<AuditLog> history(@Param("entity") String entity, @Param("id") Long id);
}
