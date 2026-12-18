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

public interface MedicineIngredientRepository extends JpaRepository<MedicineIngredient, Long> {
    @Query("select i from MedicineIngredient i join fetch i.ingredient where i.medicine.id = :id") List<MedicineIngredient> findByMedicine(@Param("id") Long id);
    @Query("select i from MedicineIngredient i join fetch i.ingredient join fetch i.medicine") List<MedicineIngredient> findAllWithRefs();
    @Modifying @Query("delete from MedicineIngredient i where i.medicine.id = :id") void deleteByMedicine(@Param("id") Long id);
}
