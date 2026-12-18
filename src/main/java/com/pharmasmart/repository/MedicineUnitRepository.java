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

public interface MedicineUnitRepository extends JpaRepository<MedicineUnit, Long> {
    List<MedicineUnit> findByMedicineIdOrderByUnitsPerBaseUnitAsc(Long medicineId);
    Optional<MedicineUnit> findByMedicineIdAndUnitNameIgnoreCase(Long medicineId, String unitName);
    @Modifying @Query("delete from MedicineUnit u where u.medicine.id = :id") void deleteByMedicine(@Param("id") Long id);
}
