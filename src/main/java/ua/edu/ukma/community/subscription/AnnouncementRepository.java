package ua.edu.ukma.community.subscription;

import java.time.OffsetDateTime;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** Черга листів про нові події (R6). */
public interface AnnouncementRepository {

    /**
     * Ставить у чергу лист кожній адресі; адреса, якій лист про цю подію вже є в черзі, пропускається.
     *
     * @return скільки листів додано
     */
    int enqueue(UUID eventId, Collection<String> emails, OffsetDateTime now);

    /**
     * Атомарно забирає в роботу до {@code limit} листів, чий час настав: збільшує {@code attempts} і відкладає
     * {@code nextAttemptAt} до {@code leaseUntil}, щоб інший воркер (другий под, паралельний потік) їх не взяв.
     * Якщо воркер упаде посеред відправки, після {@code leaseUntil} лист забере інший.
     */
    List<Announcement> claimDue(OffsetDateTime now, OffsetDateTime leaseUntil, int limit);

    /** Записує новий стан листа, який воркер забрав через {@link #claimDue}. */
    void update(Announcement announcement);

    Optional<Announcement> findByEventAndEmail(UUID eventId, String email);
}
