package ua.edu.ukma.community.subscription;

import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Repository;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

@Repository
@Profile("inmemory")
public class InMemoryAnnouncementRepository implements AnnouncementRepository {

    private final Map<UUID, Announcement> store = new LinkedHashMap<>();

    @Override
    public synchronized int enqueue(UUID eventId, Collection<String> emails, OffsetDateTime now) {
        int added = 0;
        for (String email : emails) {
            if (findByEventAndEmail(eventId, email).isEmpty()) {
                Announcement announcement = new Announcement(UUID.randomUUID(), eventId, email,
                        AnnouncementStatus.PENDING, 0, now, null, now, now);
                store.put(announcement.id(), announcement);
                added++;
            }
        }
        return added;
    }

    @Override
    public synchronized List<Announcement> claimDue(OffsetDateTime now, OffsetDateTime leaseUntil, int limit) {
        List<Announcement> due = store.values().stream()
                .filter(a -> a.status() == AnnouncementStatus.PENDING && !a.nextAttemptAt().isAfter(now))
                .sorted(Comparator.comparing(Announcement::nextAttemptAt))
                .limit(limit)
                .toList();
        return due.stream().map(a -> {
            Announcement claimed = new Announcement(a.id(), a.eventId(), a.email(), a.status(), a.attempts() + 1,
                    leaseUntil, a.lastError(), a.createdAt(), now);
            store.put(claimed.id(), claimed);
            return claimed;
        }).toList();
    }

    @Override
    public synchronized void update(Announcement announcement) {
        store.put(announcement.id(), announcement);
    }

    @Override
    public synchronized Optional<Announcement> findByEventAndEmail(UUID eventId, String email) {
        return store.values().stream()
                .filter(a -> a.eventId().equals(eventId) && a.email().equals(email))
                .findFirst();
    }
}
