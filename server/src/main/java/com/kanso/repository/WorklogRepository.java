package com.kanso.repository;

import com.kanso.domain.WorklogEntry;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface WorklogRepository extends JpaRepository<WorklogEntry, Long> {

    @Query("select w from WorklogEntry w join fetch w.jira join fetch w.author where w.jira.id = :jiraId order by w.entryDate desc, w.id desc")
    List<WorklogEntry> findByJira(@Param("jiraId") Long jiraId);

    @Query("select w from WorklogEntry w join fetch w.jira join fetch w.author where w.jira.id = :jiraId order by w.id desc")
    List<WorklogEntry> findByJiraNewestFirst(@Param("jiraId") Long jiraId, Pageable pageable);

    @Query("select max(w.entryDate) from WorklogEntry w where w.jira.id = :jiraId")
    LocalDate findLatestEntryDate(@Param("jiraId") Long jiraId);

    /** The last posted update of every Jira that has one. */
    @Query("select w from WorklogEntry w join fetch w.jira join fetch w.author "
            + "where w.id in (select max(x.id) from WorklogEntry x group by x.jira.id)")
    List<WorklogEntry> findLatestPerJira();

    @Query("select w from WorklogEntry w join fetch w.jira join fetch w.author "
            + "where w.entryDate between :from and :to order by w.entryDate asc, w.id asc")
    List<WorklogEntry> findBetween(@Param("from") LocalDate from, @Param("to") LocalDate to);

    /** Recent activity: what people posted lately. Imported history is not recent, whatever day it was saved on. */
    @Query("select w from WorklogEntry w join fetch w.jira join fetch w.author where w.imported = false "
            + "order by w.createdAt desc, w.id desc")
    List<WorklogEntry> findRecent(Pageable pageable);

    /** Updates that recorded a progress value before the given day, newest first. */
    @Query("select w from WorklogEntry w join fetch w.jira where w.progressPercent is not null "
            + "and w.entryDate < :before and w.jira.id in :jiraIds order by w.entryDate desc, w.id desc")
    List<WorklogEntry> findProgressBefore(@Param("before") LocalDate before, @Param("jiraIds") Collection<Long> jiraIds);

    Optional<WorklogEntry> findFirstByJiraIdOrderByIdDesc(Long jiraId);
}
