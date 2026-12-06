package ua.edu.ukma.community.scraper;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Джерело подій організації: Instagram-акаунт, з якого скрейпер збирає анонси (FR-021).
 *
 * @param url           канонічне посилання на профіль, див. {@link InstagramAccount#profileUrl()}
 * @param enabled       вимкнене джерело воркер не опитує, зібрані події лишаються (FR-022)
 * @param lastRunAt     останній запуск збору; {@code null}, поки воркер джерело ще не опитував (FR-028)
 * @param lastRunStatus результат останнього запуску; {@code null} разом з {@code lastRunAt}
 * @param lastError     коротко, що пішло не так; лише при {@link RunStatus#FAILED}
 */
public record ScraperSource(
        UUID id,
        UUID organizationId,
        SourceType type,
        String url,
        boolean enabled,
        OffsetDateTime lastRunAt,
        RunStatus lastRunStatus,
        String lastError,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public ScraperSource {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(organizationId, "organizationId");
        Objects.requireNonNull(type, "type");
        Objects.requireNonNull(url, "url");
        Objects.requireNonNull(createdAt, "createdAt");
        Objects.requireNonNull(updatedAt, "updatedAt");
    }

    public String username() {
        return InstagramAccount.fromProfileUrl(url).username();
    }

    public ScraperSource withEnabled(boolean newEnabled, OffsetDateTime now) {
        return new ScraperSource(id, organizationId, type, url, newEnabled, lastRunAt, lastRunStatus, lastError,
                createdAt, now);
    }

    public ScraperSource withRun(RunStatus status, String error, OffsetDateTime at) {
        return new ScraperSource(id, organizationId, type, url, enabled, at, status,
                status == RunStatus.FAILED ? error : null, createdAt, at);
    }
}
