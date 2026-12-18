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

public interface SupplierRepository extends JpaRepository<Supplier, Long> {
    @Query("select s from Supplier s where lower(s.supplierName) like lower(concat('%', :q, '%')) or lower(s.gstNumber) like lower(concat('%', :q, '%'))") Page<Supplier> search(@Param("q") String q, Pageable p);
    List<Supplier> findByStatusOrderBySupplierName(String status);
}
