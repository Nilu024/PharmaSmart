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

public interface PrescriptionRepository extends JpaRepository<Prescription, Long> {
    @Query(value = "select p from Prescription p left join fetch p.customer c where :q = '' or lower(p.prescriptionNumber) like lower(concat('%', :q, '%')) or lower(p.doctorName) like lower(concat('%', :q, '%')) or lower(c.customerName) like lower(concat('%', :q, '%'))", countQuery = "select count(p) from Prescription p left join p.customer c where :q = '' or lower(p.prescriptionNumber) like lower(concat('%', :q, '%')) or lower(p.doctorName) like lower(concat('%', :q, '%')) or lower(c.customerName) like lower(concat('%', :q, '%'))") Page<Prescription> search(@Param("q") String q, Pageable p);
    @Query("select p from Prescription p left join fetch p.customer where p.verificationStatus = 'VERIFIED' order by p.id desc") List<Prescription> findVerified();
}
