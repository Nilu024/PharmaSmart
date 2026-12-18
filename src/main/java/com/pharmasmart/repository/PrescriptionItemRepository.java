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

public interface PrescriptionItemRepository extends JpaRepository<PrescriptionItem, Long> {
    @Query("select i from PrescriptionItem i join fetch i.medicine where i.prescription.id = :id order by i.id") List<PrescriptionItem> findByPrescription(@Param("id") Long id);
    boolean existsByPrescriptionIdAndMedicineId(Long prescriptionId, Long medicineId);
}
