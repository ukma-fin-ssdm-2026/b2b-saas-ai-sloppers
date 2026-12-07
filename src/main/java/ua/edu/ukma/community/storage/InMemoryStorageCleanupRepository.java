package ua.edu.ukma.community.storage;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("inmemory")
public class InMemoryStorageCleanupRepository implements StorageCleanupRepository {

    private final Map<UUID, CleanupTask> store = new LinkedHashMap<>();

    @Override
    public synchronized void enqueue(CleanupTask.Kind kind, String target, OffsetDateTime firstAttemptAt,
                                     OffsetDateTime now) {
        if (find(kind, target).isEmpty()) {
            CleanupTask task = new CleanupTask(UUID.randomUUID(), kind, target, CleanupTask.Status.PENDING, 0,
                    firstAttemptAt, null, now, now);
            store.put(task.id(), task);
        }
    }

    @Override
    public synchronized List<CleanupTask> claimDue(OffsetDateTime now, OffsetDateTime leaseUntil, int limit) {
        List<CleanupTask> due = store.values().stream()
                .filter(t -> t.status() == CleanupTask.Status.PENDING && !t.nextAttemptAt().isAfter(now))
                .sorted(Comparator.comparing(CleanupTask::nextAttemptAt))
                .limit(limit)
                .toList();
        return due.stream().map(t -> {
            CleanupTask claimed = new CleanupTask(t.id(), t.kind(), t.target(), t.status(), t.attempts() + 1,
                    leaseUntil, t.lastError(), t.createdAt(), now);
            store.put(claimed.id(), claimed);
            return claimed;
        }).toList();
    }

    @Override
    public synchronized void update(CleanupTask task) {
        store.put(task.id(), task);
    }

    @Override
    public synchronized void delete(UUID id) {
        store.remove(id);
    }

    @Override
    public synchronized Optional<CleanupTask> find(CleanupTask.Kind kind, String target) {
        return store.values().stream()
                .filter(t -> t.kind() == kind && t.target().equals(target))
                .findFirst();
    }
}
