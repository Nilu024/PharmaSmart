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

public interface ExpiryActionRepository extends JpaRepository<ExpiryAction, Long> {
    @Query("select a from ExpiryAction a join fetch a.batch b join fetch b.medicine where a.status in :statuses order by a.valueAtRisk desc") List<ExpiryAction> findByStatuses(@Param("statuses") Collection<String> statuses);
    Optional<ExpiryAction> findFirstByBatchIdAndStatusIn(Long batchId, Collection<String> statuses);
}
