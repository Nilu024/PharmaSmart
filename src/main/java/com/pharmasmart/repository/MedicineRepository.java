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

public interface MedicineRepository extends JpaRepository<Medicine, Long> {
    @Query("select m from Medicine m where lower(m.medicineName) like lower(concat('%', :q, '%')) or lower(m.brandName) like lower(concat('%', :q, '%')) or m.barcode = :q") Page<Medicine> search(@Param("q") String q, Pageable p);
    @Query("select m from Medicine m where m.status = 'ACTIVE' and (lower(m.medicineName) like lower(concat('%', :q, '%')) or lower(m.brandName) like lower(concat('%', :q, '%')) or m.barcode = :q) order by m.medicineName") List<Medicine> searchActive(@Param("q") String q, Pageable p);
    Optional<Medicine> findByBarcode(String barcode);
    Optional<Medicine> findFirstByMedicineNameIgnoreCase(String name);
    List<Medicine> findByStatusOrderByMedicineName(String status);
}
