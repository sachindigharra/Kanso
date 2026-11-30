package com.kanso.config;

import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties(prefix = "kanso")
public record KansoProperties(
        Jwt jwt,
        Cors cors,
        Storage storage,
        Escalation escalation,
        Notifications notifications,
        Seed seed,
        Registration registration) {

    public KansoProperties {
        if (registration == null) {
            registration = new Registration(true, true);
        }
    }

    public record Jwt(String secret, long expirationMinutes) {}

    public record Cors(java.util.List<String> allowedOrigins) {}

    public record Storage(String dir) {}

    public record Escalation(int openPointDays, int deadlineWarningDays) {}

    public record Notifications(String teamsWebhookUrl, String emailFrom) {}

    public record Seed(boolean enabled) {}

    /** Self-service sign-up. New users are always Viewers; approval is required unless switched off. */
    public record Registration(boolean enabled, boolean requireApproval) {}
}
