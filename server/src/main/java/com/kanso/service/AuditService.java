package com.kanso.service;

import com.kanso.domain.AuditLog;
import com.kanso.domain.Jira;
import com.kanso.domain.User;
import com.kanso.repository.AuditLogRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

import java.util.Objects;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class AuditService {

    private final AuditLogRepository logs;

    /**
     * Applies a field change and records it. A null new value or an unchanged value is ignored.
     * Returns true when the value changed.
     */
    public <T> boolean change(Jira jira, User actor, String action, String field, T oldValue, T newValue, Consumer<T> setter) {
        if (newValue == null || Objects.equals(oldValue, newValue)) {
            return false;
        }
        setter.accept(newValue);
        record(jira, actor, action, field, oldValue, newValue);
        return true;
    }

    /** Records who changed what on a Jira. A null actor is logged as "System". */
    public void record(Jira jira, User actor, String action, String field, Object oldValue, Object newValue) {
        AuditLog entry = new AuditLog();
        if (jira != null) {
            entry.setJiraId(jira.getId());
            entry.setJiraKey(jira.getJiraKey());
        }
        entry.setAction(action);
        entry.setField(field);
        entry.setOldValue(truncate(oldValue));
        entry.setNewValue(truncate(newValue));
        if (actor != null) {
            entry.setUserId(actor.getId());
            entry.setUserName(actor.getName());
        } else {
            entry.setUserName("System");
        }
        logs.save(entry);
    }

    private static String truncate(Object value) {
        if (value == null) {
            return null;
        }
        String text = String.valueOf(value);
        return text.length() > 1900 ? text.substring(0, 1900) + "…" : text;
    }
}
