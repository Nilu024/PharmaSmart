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

public interface NotificationRepository extends JpaRepository<Notification, Long> {
    @Query(value = "select n from Notification n where n.recipient is null or n.recipient.id = :uid order by n.id desc", countQuery = "select count(n) from Notification n where n.recipient is null or n.recipient.id = :uid") Page<Notification> forUser(@Param("uid") Long uid, Pageable p);
    @Query("select count(n) from Notification n where n.read = false and (n.recipient is null or n.recipient.id = :uid)") long countUnread(@Param("uid") Long uid);
    @Query("select count(n) > 0 from Notification n where n.notificationType = :t and n.referenceType = :rt and n.referenceId = :rid and n.createdAt >= :since") boolean existsRecent(@Param("t") String type, @Param("rt") String refType, @Param("rid") Long refId, @Param("since") LocalDateTime since);
    @Modifying @Query("update Notification n set n.read = true where n.read = false and (n.recipient is null or n.recipient.id = :uid)") int markAllRead(@Param("uid") Long uid);
}
