package com.kanso.repository;

import com.kanso.domain.Jira;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface JiraRepository extends JpaRepository<Jira, Long>, JpaSpecificationExecutor<Jira> {
    boolean existsByJiraKeyIgnoreCase(String jiraKey);

    List<Jira> findByMonth(String month);

    @Query("select distinct j.month from Jira j order by j.month desc")
    List<String> findDistinctMonths();
}
