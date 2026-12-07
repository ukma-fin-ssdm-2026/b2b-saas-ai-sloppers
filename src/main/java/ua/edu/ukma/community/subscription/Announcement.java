package ua.edu.ukma.community.subscription;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Лист одному підписнику про одну подію (R6).
 *
 * @param attempts      скільки разів воркер уже брав лист у роботу
 * @param nextAttemptAt для {@link AnnouncementStatus#PENDING} — не раніше за цей час
 */
public record Announcement(
        UUID id,
        UUID eventId,
        String email,
        AnnouncementStatus status,
        int attempts,
        OffsetDateTime nextAttemptAt,
        String lastError,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public Announcement sent(OffsetDateTime now) {
        return new Announcement(id, eventId, email, AnnouncementStatus.SENT, attempts, now, null, createdAt, now);
    }

    public Announcement retryAt(OffsetDateTime next, String error, OffsetDateTime now) {
        return new Announcement(id, eventId, email, AnnouncementStatus.PENDING, attempts, next, error, createdAt, now);
    }

    public Announcement failed(String error, OffsetDateTime now) {
        return new Announcement(id, eventId, email, AnnouncementStatus.FAILED, attempts, now, error, createdAt, now);
    }

    public Announcement cancelled(String reason, OffsetDateTime now) {
        return new Announcement(id, eventId, email, AnnouncementStatus.CANCELLED, attempts, now, reason, createdAt,
                now);
    }
}
