package com.kanso.repository;

import com.kanso.domain.AuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.Instant;
import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByJiraIdOrderByCreatedAtDescIdDesc(Long jiraId);

    List<AuditLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);

    /** Every phase transition, oldest first; used to reconstruct which phase a Jira was in at a point in time. */
    @Query("select a from AuditLog a where a.action = 'PHASE_CHANGED' order by a.createdAt asc, a.id asc")
    List<AuditLog> findAllPhaseChanges();

    @Query("select a from AuditLog a where a.action = 'PHASE_CHANGED' and a.createdAt >= :from and a.createdAt < :to "
            + "order by a.createdAt asc, a.id asc")
    List<AuditLog> findPhaseChangesBetween(@Param("from") Instant from, @Param("to") Instant to);
}
