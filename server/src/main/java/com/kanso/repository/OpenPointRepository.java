package com.kanso.repository;

import com.kanso.domain.ItemStatus;
import com.kanso.domain.OpenPoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface OpenPointRepository extends JpaRepository<OpenPoint, Long> {
    List<OpenPoint> findByJiraIdOrderByCreatedAtDesc(Long jiraId);

    long countByJiraIdAndStatus(Long jiraId, ItemStatus status);

    @Query("select o from OpenPoint o join fetch o.jira where o.status = com.kanso.domain.ItemStatus.OPEN")
    List<OpenPoint> findAllOpenWithJira();

    /** Rows of [jiraId, count] for open points. */
    @Query("select o.jira.id, count(o) from OpenPoint o where o.status = com.kanso.domain.ItemStatus.OPEN group by o.jira.id")
    List<Object[]> countOpenGroupedByJira();

    /** Rows of [jiraId, count] for all raised points regardless of status. */
    @Query("select o.jira.id, count(o) from OpenPoint o group by o.jira.id")
    List<Object[]> countAllGroupedByJira();
}
