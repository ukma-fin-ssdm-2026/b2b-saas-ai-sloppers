package ua.edu.ukma.community.storage;

import java.time.OffsetDateTime;
import java.util.UUID;

/**
 * Файл чи папка в сховищі, які не вдалося видалити з першого разу (R7).
 *
 * @param target публічний URL файлу ({@link Kind#FILE}) чи шлях папки в бакеті ({@link Kind#FOLDER})
 */
public record CleanupTask(
        UUID id,
        Kind kind,
        String target,
        Status status,
        int attempts,
        OffsetDateTime nextAttemptAt,
        String lastError,
        OffsetDateTime createdAt,
        OffsetDateTime updatedAt
) {

    public enum Kind {
        FILE,
        FOLDER
    }

    public enum Status {
        PENDING,
        /** Спроби вичерпано: файл треба прибрати вручну в Supabase Dashboard. */
        FAILED
    }

    public CleanupTask retryAt(OffsetDateTime next, String error, OffsetDateTime now) {
        return new CleanupTask(id, kind, target, Status.PENDING, attempts, next, error, createdAt, now);
    }

    public CleanupTask failed(String error, OffsetDateTime now) {
        return new CleanupTask(id, kind, target, Status.FAILED, attempts, now, error, createdAt, now);
    }
}
