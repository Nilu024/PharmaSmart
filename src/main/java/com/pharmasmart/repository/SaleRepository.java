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

public interface SaleRepository extends JpaRepository<Sale, Long> {
    Optional<Sale> findByIdempotencyKey(String key);
    @Query(value = "select s from Sale s left join fetch s.customer c where :q = '' or lower(s.invoiceNumber) like lower(concat('%', :q, '%')) or lower(c.customerName) like lower(concat('%', :q, '%'))", countQuery = "select count(s) from Sale s left join s.customer c where :q = '' or lower(s.invoiceNumber) like lower(concat('%', :q, '%')) or lower(c.customerName) like lower(concat('%', :q, '%'))") Page<Sale> search(@Param("q") String q, Pageable p);
}
