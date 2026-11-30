package com.kanso.repository;

import com.kanso.domain.Blocker;
import com.kanso.domain.ItemStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface BlockerRepository extends JpaRepository<Blocker, Long> {
    List<Blocker> findByJiraIdOrderByCreatedAtDesc(Long jiraId);

    long countByJiraIdAndStatus(Long jiraId, ItemStatus status);

    /** Rows of [jiraId, count] for open blockers. */
    @Query("select b.jira.id, count(b) from Blocker b where b.status = com.kanso.domain.ItemStatus.OPEN group by b.jira.id")
    List<Object[]> countOpenGroupedByJira();

    @Query("select b from Blocker b join fetch b.jira left join fetch b.raisedBy "
            + "where b.status = com.kanso.domain.ItemStatus.OPEN order by b.createdAt asc")
    List<Blocker> findAllOpenWithJira();
}
