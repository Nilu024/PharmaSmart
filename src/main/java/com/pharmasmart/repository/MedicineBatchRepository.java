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

public interface MedicineBatchRepository extends JpaRepository<MedicineBatch, Long> {
	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from MedicineBatch b where b.medicine.id = :mid and b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate >= :today and (b.availableQuantity - b.reservedQuantity) > 0 order by b.expiryDate asc, b.id asc")
	List<MedicineBatch> lockEligible(@Param("mid") Long mid, @Param("today") LocalDate today);

	@Query("select b from MedicineBatch b where b.medicine.id = :mid and b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate >= :today and (b.availableQuantity - b.reservedQuantity) > 0 order by b.expiryDate asc, b.id asc")
	List<MedicineBatch> findEligible(@Param("mid") Long mid, @Param("today") LocalDate today);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from MedicineBatch b where b.id = :id")
	Optional<MedicineBatch> lockById(@Param("id") Long id);

	@Lock(LockModeType.PESSIMISTIC_WRITE)
	@Query("select b from MedicineBatch b where b.medicine.id = :mid and b.batchNumber = :bn")
	Optional<MedicineBatch> lockByMedicineAndNumber(@Param("mid") Long mid, @Param("bn") String bn);

	@Query(value = "select b from MedicineBatch b join fetch b.medicine m where (lower(m.medicineName) like lower(concat('%', :q, '%')) or lower(b.batchNumber) like lower(concat('%', :q, '%'))) and b.status in :statuses", countQuery = "select count(b) from MedicineBatch b join b.medicine m where (lower(m.medicineName) like lower(concat('%', :q, '%')) or lower(b.batchNumber) like lower(concat('%', :q, '%'))) and b.status in :statuses")
	Page<MedicineBatch> search(@Param("q") String q, @Param("statuses") Collection<BatchStatus> statuses, Pageable p);

	@Query("select b from MedicineBatch b join fetch b.medicine where b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.availableQuantity > 0 and b.expiryDate between :from and :to order by b.expiryDate, b.id")
	List<MedicineBatch> findExpiring(@Param("from") LocalDate from, @Param("to") LocalDate to);

	@Query("select b from MedicineBatch b join fetch b.medicine where b.status in (com.pharmasmart.constants.BatchStatus.ACTIVE, com.pharmasmart.constants.BatchStatus.EXPIRED) and b.availableQuantity > 0 and b.expiryDate < :today order by b.expiryDate")
	List<MedicineBatch> findExpiredWithStock(@Param("today") LocalDate today);

	@Query("select b from MedicineBatch b where b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate < :today")
	List<MedicineBatch> findActivePastExpiry(@Param("today") LocalDate today);

	@Query("select coalesce(sum(b.availableQuantity - b.reservedQuantity), 0) from MedicineBatch b where b.medicine.id = :mid and b.status = com.pharmasmart.constants.BatchStatus.ACTIVE and b.expiryDate >= :today")
	BigDecimal usableStock(@Param("mid") Long mid, @Param("today") LocalDate today);

	@Query("select b from MedicineBatch b join fetch b.medicine where b.availableQuantity > 0 order by b.medicine.medicineName, b.expiryDate")
	List<MedicineBatch> findAllInStock();
}
