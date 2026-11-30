package com.kanso.repository;

import com.kanso.domain.AuditLog;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface AuditLogRepository extends JpaRepository<AuditLog, Long> {
    List<AuditLog> findByJiraIdOrderByCreatedAtDescIdDesc(Long jiraId);

    List<AuditLog> findAllByOrderByCreatedAtDescIdDesc(Pageable pageable);
}
