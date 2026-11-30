package com.kanso.service;

import com.kanso.config.KansoProperties;
import com.kanso.domain.Jira;
import com.kanso.domain.Notification;
import com.kanso.domain.Role;
import com.kanso.domain.User;
import com.kanso.repository.NotificationRepository;
import com.kanso.repository.UserRepository;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.mail.SimpleMailMessage;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;

import java.util.LinkedHashMap;
import java.util.Map;

/**
 * Creates in-app notifications and, when configured, mirrors them to a Microsoft Teams
 * incoming webhook and to e-mail. External delivery failures never break the business operation.
 */
@Service
public class NotificationService {

    private static final Logger log = LoggerFactory.getLogger(NotificationService.class);

    private final NotificationRepository notifications;
    private final UserRepository users;
    private final KansoProperties properties;
    private final ObjectProvider<JavaMailSender> mailSender;
    private final RestClient restClient = RestClient.create();

    public NotificationService(NotificationRepository notifications, UserRepository users,
                               KansoProperties properties, ObjectProvider<JavaMailSender> mailSender) {
        this.notifications = notifications;
        this.users = users;
        this.properties = properties;
        this.mailSender = mailSender;
    }

    public void notify(User to, String jiraKey, String type, String message) {
        if (to == null) {
            return;
        }
        Notification n = new Notification();
        n.setUser(to);
        n.setJiraKey(jiraKey);
        n.setType(type);
        n.setMessage(message);
        notifications.save(n);
        deliverExternally(to, jiraKey, message);
    }

    /** Skips the notification when the user already has an unread one of the same type for the Jira. */
    public void notifyOnce(User to, String jiraKey, String type, String message) {
        if (to == null || notifications.existsByUserIdAndJiraKeyAndTypeAndReadFalse(to.getId(), jiraKey, type)) {
            return;
        }
        notify(to, jiraKey, type, message);
    }

    /** Notifies everyone assigned to the Jira (except the actor) and optionally all admins. */
    public void notifyJiraTeam(Jira jira, User actor, String type, String message, boolean includeAdmins) {
        Map<Long, User> recipients = new LinkedHashMap<>();
        for (User u : new User[]{jira.getAssignedBa(), jira.getAssignedDeveloper(), jira.getAssignedTester()}) {
            if (u != null) {
                recipients.put(u.getId(), u);
            }
        }
        if (includeAdmins) {
            users.findByRoleAndActiveTrue(Role.ADMIN).forEach(a -> recipients.put(a.getId(), a));
        }
        if (actor != null) {
            recipients.remove(actor.getId());
        }
        recipients.values().forEach(u -> notify(u, jira.getJiraKey(), type, message));
    }

    private void deliverExternally(User to, String jiraKey, String message) {
        String text = (jiraKey == null ? "" : "[" + jiraKey + "] ") + message;
        String webhook = properties.notifications().teamsWebhookUrl();
        if (StringUtils.hasText(webhook)) {
            try {
                restClient.post().uri(webhook).body(Map.of("text", text)).retrieve().toBodilessEntity();
            } catch (Exception e) {
                log.warn("Teams webhook delivery failed: {}", e.getMessage());
            }
        }
        JavaMailSender sender = mailSender.getIfAvailable();
        String from = properties.notifications().emailFrom();
        if (sender != null && StringUtils.hasText(from)) {
            try {
                SimpleMailMessage mail = new SimpleMailMessage();
                mail.setFrom(from);
                mail.setTo(to.getEmail());
                mail.setSubject("Kanso: " + (jiraKey == null ? "notification" : jiraKey));
                mail.setText(text);
                sender.send(mail);
            } catch (Exception e) {
                log.warn("E-mail delivery to {} failed: {}", to.getEmail(), e.getMessage());
            }
        }
    }
}
