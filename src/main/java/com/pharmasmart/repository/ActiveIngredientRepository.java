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

public interface ActiveIngredientRepository extends JpaRepository<ActiveIngredient, Long> {
    @Query("select a from ActiveIngredient a where lower(a.ingredientName) like lower(concat('%', :q, '%'))") Page<ActiveIngredient> search(@Param("q") String q, Pageable p);
    List<ActiveIngredient> findAllByOrderByIngredientName();
}
