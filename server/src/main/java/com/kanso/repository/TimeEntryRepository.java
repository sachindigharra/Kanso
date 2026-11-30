package com.kanso.repository;

import com.kanso.domain.TimeEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;

public interface TimeEntryRepository extends JpaRepository<TimeEntry, Long> {
    List<TimeEntry> findByJiraIdOrderByWorkDateDescIdDesc(Long jiraId);

    @Query("select coalesce(sum(t.hours), 0) from TimeEntry t where t.jira.id = :jiraId")
    double sumHours(@Param("jiraId") Long jiraId);
}
