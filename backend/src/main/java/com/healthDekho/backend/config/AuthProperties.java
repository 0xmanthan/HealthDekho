package com.healthDekho.backend.config;

import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.util.List;
import java.util.Locale;
import java.util.Optional;

/**
 * Login settings for the shared team environment. The shared customers table has no password column,
 * so every user logs in with their email and this one password (APP_SHARED_PASSWORD).
 * {@code staffEmails} (STAFF_EMAILS, comma-separated) can log in without a customer row and may only search policies.
 * Startup fails if the password is missing.
 */
@Validated
@ConfigurationProperties(prefix = "healthdekho.auth")
public record AuthProperties(
        @NotBlank(message = "must be set (set APP_SHARED_PASSWORD)") String sharedPassword,
        List<String> staffEmails) {

    public AuthProperties {
        staffEmails = staffEmails == null ? List.of() : staffEmails.stream()
                .map(String::trim)
                .filter(e -> !e.isEmpty())
                .map(e -> e.toLowerCase(Locale.ROOT))
                .toList();
    }

    /** The configured staff email matching {@code email} (any letter case), if there is one. */
    public Optional<String> staffEmail(String email) {
        String wanted = email.trim().toLowerCase(Locale.ROOT);
        return staffEmails.stream().filter(wanted::equals).findFirst();
    }
}
