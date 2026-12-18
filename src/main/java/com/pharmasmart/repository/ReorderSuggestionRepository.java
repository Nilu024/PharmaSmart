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

public interface ReorderSuggestionRepository extends JpaRepository<ReorderSuggestion, Long> {
    @Query(value = "select r from ReorderSuggestion r join fetch r.medicine left join fetch r.suggestedSupplier order by r.id desc", countQuery = "select count(r) from ReorderSuggestion r") Page<ReorderSuggestion> recent(Pageable p);
    Optional<ReorderSuggestion> findFirstByMedicineIdAndStatus(Long medicineId, String status);
}
