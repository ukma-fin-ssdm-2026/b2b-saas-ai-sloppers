package ua.edu.ukma.community.storage;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Черга повторних видалень у сховищі (R7); той самий принцип, що й у черзі листів (R6). */
public interface StorageCleanupRepository {

    /** Ставить у чергу з першою спробою не раніше {@code firstAttemptAt}; якщо ціль уже там — нічого не робить. */
    void enqueue(CleanupTask.Kind kind, String target, OffsetDateTime firstAttemptAt, OffsetDateTime now);

    /** Атомарно забирає в роботу належні задачі, рахує спробу й відкладає до {@code leaseUntil}. */
    List<CleanupTask> claimDue(OffsetDateTime now, OffsetDateTime leaseUntil, int limit);

    void update(CleanupTask task);

    /** Видалення вдалося — задачі більше немає. */
    void delete(UUID id);

    Optional<CleanupTask> find(CleanupTask.Kind kind, String target);
}
