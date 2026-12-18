package com.pharmasmart.repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.*;
import com.pharmasmart.constants.BatchStatus;
import com.pharmasmart.entity.*;
import jakarta.persistence.LockModeType;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.*;
import org.springframework.data.repository.query.Param;

public interface SalesReturnItemRepository extends JpaRepository<SalesReturnItem, Long> {
    @Query("select i from SalesReturnItem i join fetch i.saleItem si join fetch si.medicine join fetch i.batch where i.salesReturn.id = :id") List<SalesReturnItem> findByReturn(@Param("id") Long id);
    @Query("select coalesce(sum(i.returnQuantity), 0) from SalesReturnItem i where i.saleItem.id = :id and i.salesReturn.status <> 'REJECTED'") BigDecimal returnedQuantity(@Param("id") Long saleItemId);
}
