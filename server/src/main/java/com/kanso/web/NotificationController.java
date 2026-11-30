package com.kanso.web;

import com.kanso.domain.Notification;
import com.kanso.dto.Views.AuditView;
import com.kanso.dto.Views.NotificationView;
import com.kanso.dto.Views.UnreadCount;
import com.kanso.repository.AuditLogRepository;
import com.kanso.repository.NotificationRepository;
import com.kanso.security.CurrentUser;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.bind.annotation.*;

import java.util.List;

@RestController
@RequestMapping("/api")
@RequiredArgsConstructor
public class NotificationController {

    private final NotificationRepository notifications;
    private final AuditLogRepository auditLogs;
    private final CurrentUser currentUser;

    @GetMapping("/notifications")
    @Transactional(readOnly = true)
    public List<NotificationView> list() {
        return notifications.findByUserIdOrderByCreatedAtDesc(currentUser.get().getId(), PageRequest.of(0, 100))
                .stream().map(NotificationView::of).toList();
    }

    @GetMapping("/notifications/unread-count")
    public UnreadCount unreadCount() {
        return new UnreadCount(notifications.countByUserIdAndReadFalse(currentUser.get().getId()));
    }

    @PostMapping("/notifications/{id}/read")
    @Transactional
    public void markRead(@PathVariable Long id) {
        Notification n = notifications.findByIdAndUserId(id, currentUser.get().getId())
                .orElseThrow(() -> ApiException.notFound("Notification"));
        n.setRead(true);
    }

    @PostMapping("/notifications/read-all")
    @Transactional
    public void markAllRead() {
        notifications.findByUserIdAndReadFalse(currentUser.get().getId()).forEach(n -> n.setRead(true));
    }

    /** Global audit log across all Jira, newest first. */
    @GetMapping("/audit")
    @PreAuthorize("hasRole('ADMIN')")
    public List<AuditView> audit(@RequestParam(defaultValue = "200") int limit) {
        int size = Math.min(Math.max(limit, 1), 1000);
        return auditLogs.findAllByOrderByCreatedAtDescIdDesc(PageRequest.of(0, size)).stream().map(AuditView::of).toList();
    }
}
