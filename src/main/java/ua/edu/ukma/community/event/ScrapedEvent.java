package ua.edu.ukma.community.event;

import java.time.OffsetDateTime;
import java.util.Objects;
import java.util.UUID;

/**
 * Подія, яку скрейпер розпізнав у пості (FR-024). Назва, час і посилання на пост обов'язкові;
 * локація й опис — ні: модель не завжди їх знаходить. Порожні стають {@code null}, задовгі обрізаються.
 */
public record ScrapedEvent(
        UUID organizationId,
        UUID sourceId,
        String externalPostId,
        String title,
        OffsetDateTime startsAt,
        String originalUrl,
        String location,
        String description
) {

    public ScrapedEvent {
        Objects.requireNonNull(organizationId, "organizationId");
        Objects.requireNonNull(sourceId, "sourceId");
        Objects.requireNonNull(externalPostId, "externalPostId");
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(startsAt, "startsAt");
        Objects.requireNonNull(originalUrl, "originalUrl");
        title = title.strip();
        if (title.length() < EventRules.TITLE_MIN || title.length() > EventRules.TITLE_MAX) {
            throw new IllegalArgumentException("Назва події має містити від " + EventRules.TITLE_MIN
                    + " до " + EventRules.TITLE_MAX + " символів");
        }
        if (externalPostId.isBlank() || externalPostId.length() > EventRules.EXTERNAL_POST_ID_MAX) {
            throw new IllegalArgumentException("Некоректний ідентифікатор поста");
        }
        if (!EventRules.isValidUrl(originalUrl)) {
            throw new IllegalArgumentException(EventRules.URL_MESSAGE);
        }
        location = optional(location, EventRules.LOCATION_MAX);
        description = optional(description, EventRules.DESCRIPTION_MAX);
    }

    /** Подія без локації й опису. */
    public ScrapedEvent(UUID organizationId, UUID sourceId, String externalPostId, String title,
                        OffsetDateTime startsAt, String originalUrl) {
        this(organizationId, sourceId, externalPostId, title, startsAt, originalUrl, null, null);
    }

    private static String optional(String value, int maxLength) {
        if (value == null || value.isBlank()) {
            return null;
        }
        String stripped = value.strip();
        return stripped.length() <= maxLength ? stripped : stripped.substring(0, maxLength);
    }
}
