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

public interface GoodsReceiptItemRepository extends JpaRepository<GoodsReceiptItem, Long> {
    List<GoodsReceiptItem> findByGoodsReceiptId(Long id);
    @Query("select coalesce(sum(i.acceptedQuantity), 0) from GoodsReceiptItem i where i.purchaseOrderItem.id = :id") BigDecimal acceptedFor(@Param("id") Long poItemId);
}
