package com.kanso.repository;

import com.kanso.domain.DocType;
import com.kanso.domain.JiraDocument;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;

import java.util.List;

public interface DocumentRepository extends JpaRepository<JiraDocument, Long> {
    List<JiraDocument> findByJiraIdOrderByUploadedAtDesc(Long jiraId);

    boolean existsByJiraIdAndDocType(Long jiraId, DocType docType);

    @Query("select distinct d.jira.id from JiraDocument d where d.docType = com.kanso.domain.DocType.FSD")
    List<Long> findJiraIdsWithFsd();
}
