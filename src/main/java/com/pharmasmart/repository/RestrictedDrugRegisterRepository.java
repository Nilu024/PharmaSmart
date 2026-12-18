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

public interface RestrictedDrugRegisterRepository extends JpaRepository<RestrictedDrugRegister, Long> {
    @Query(value = "select r from RestrictedDrugRegister r join fetch r.medicine join fetch r.batch where r.dispensedAt >= :from and r.dispensedAt < :to order by r.dispensedAt desc", countQuery = "select count(r) from RestrictedDrugRegister r where r.dispensedAt >= :from and r.dispensedAt < :to") Page<RestrictedDrugRegister> between(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to, Pageable p);
    @Query("select r from RestrictedDrugRegister r join fetch r.medicine join fetch r.batch join fetch r.sale join fetch r.dispensedBy where r.dispensedAt >= :from and r.dispensedAt < :to order by r.dispensedAt") List<RestrictedDrugRegister> listBetween(@Param("from") LocalDateTime from, @Param("to") LocalDateTime to);
}
