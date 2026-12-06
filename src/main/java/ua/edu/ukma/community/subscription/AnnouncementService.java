package ua.edu.ukma.community.subscription;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import ua.edu.ukma.community.common.LogSafe;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.event.Event;
import ua.edu.ukma.community.event.EventService;
import ua.edu.ukma.community.organization.Organization;
import ua.edu.ukma.community.organization.OrganizationService;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

/**
 * Листи підписникам про нову подію з повторними спробами (Lab 09, R6).
 *
 * <p>При публікації кожен лист стає рядком черги ({@link #enqueue}) і одразу пробує піти. Не пішов —
 * наступна спроба через {@link #BACKOFF} (1 хв, 5 хв, 30 хв, 2 год); після {@value #MAX_ATTEMPTS} спроб
 * лист позначається {@code FAILED} з ERROR у лозі й лишається в таблиці для розбору. Повтори забирає
 * {@link AnnouncementScheduler}. Тож хвилинний збій SMTP чи ліміт Gmail уже не «з'їдають» листи мовчки.
 */
@Service
public class AnnouncementService {

    static final int MAX_ATTEMPTS = 5;
    /** Пауза перед наступною спробою після N-ї невдалої: індекс — N − 1. */
    static final List<Duration> BACKOFF = List.of(
            Duration.ofMinutes(1), Duration.ofMinutes(5), Duration.ofMinutes(30), Duration.ofHours(2));
    /** Скільки лист «належить» воркеру, що його забрав; якщо под упав, після цього лист забере інший. */
    static final Duration LEASE = Duration.ofMinutes(10);
    static final int BATCH = 50;
    private static final int MAX_ERROR_LENGTH = 500;

    private static final Logger LOG = LoggerFactory.getLogger(AnnouncementService.class);
    /** Події, яких більше немає в публічному доступі: лист про них скасовується, а не повторюється. */
    private static final Set<ErrorCode> GONE = Set.of(ErrorCode.EVENT_NOT_FOUND, ErrorCode.ORGANIZATION_NOT_FOUND);

    private final AnnouncementRepository announcements;
    private final SubscriptionRepository subscriptions;
    private final EventService events;
    private final OrganizationService organizations;
    private final EventAnnouncementMailer mailer;
    private final Clock clock;

    public AnnouncementService(AnnouncementRepository announcements, SubscriptionRepository subscriptions,
                               EventService events, OrganizationService organizations,
                               EventAnnouncementMailer mailer, Clock clock) {
        this.announcements = announcements;
        this.subscriptions = subscriptions;
        this.events = events;
        this.organizations = organizations;
        this.mailer = mailer;
        this.clock = clock;
    }

    /** Ставить у чергу лист кожному активному підписнику організації; повторна публікація листів не дублює. */
    public int enqueue(Event event) {
        List<String> emails = subscriptions.findActiveSubscriberEmails(event.organizationId());
        if (emails.isEmpty()) {
            return 0;
        }
        int added = announcements.enqueue(event.id(), emails, OffsetDateTime.now(clock));
        LOG.info("Queued {} announcement(s) of event {}", added, LogSafe.of(event.id()));
        return added;
    }

    /**
     * Надсилає всі листи, чий час настав, пачками по {@value #BATCH}. Безпечно викликати паралельно
     * з кількох потоків і подів: кожен лист забирає рівно один воркер.
     *
     * @return скільки листів пішло
     */
    public int deliverDue() {
        int sent = 0;
        List<Announcement> batch;
        do {
            OffsetDateTime now = OffsetDateTime.now(clock);
            batch = announcements.claimDue(now, now.plus(LEASE), BATCH);
            Map<UUID, Optional<Content>> contents = new HashMap<>();
            for (Announcement announcement : batch) {
                Optional<Content> content = contents.computeIfAbsent(announcement.eventId(), this::content);
                if (deliver(announcement, content)) {
                    sent++;
                }
            }
        } while (batch.size() == BATCH);
        return sent;
    }

    private boolean deliver(Announcement announcement, Optional<Content> content) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        if (content.isEmpty()) {
            announcements.update(announcement.cancelled("Подію знято з публікації", now));
            return false;
        }
        try {
            mailer.sendNewEvent(announcement.email(), content.get().organization(), content.get().event());
            announcements.update(announcement.sent(now));
            return true;
        } catch (RuntimeException e) {
            // будь-який збій відправки (SMTP, мережа) — привід повторити, а не загубити лист
            String error = truncate(e.getClass().getSimpleName() + ": " + e.getMessage());
            if (announcement.attempts() >= MAX_ATTEMPTS) {
                announcements.update(announcement.failed(error, now));
                LOG.error("Giving up announcing event {} to {} after {} attempts: {}",
                        LogSafe.of(announcement.eventId()), LogSafe.of(announcement.email()),
                        announcement.attempts(), LogSafe.of(error));
            } else {
                OffsetDateTime next = now.plus(BACKOFF.get(announcement.attempts() - 1));
                announcements.update(announcement.retryAt(next, error, now));
                LOG.warn("Announcing event {} to {} failed (attempt {}), retry at {}: {}",
                        LogSafe.of(announcement.eventId()), LogSafe.of(announcement.email()),
                        announcement.attempts(), next, LogSafe.of(error));
            }
            return false;
        }
    }

    /**
     * Те, що потрапляє в лист. Порожньо, якщо подію зняли з публікації, видалили чи архівували організацію;
     * інші збої (БД недоступна) не ковтаються: лист лишається в роботі й повториться після {@link #LEASE}.
     */
    private Optional<Content> content(UUID eventId) {
        try {
            Event event = events.getPublished(eventId);
            return Optional.of(new Content(event, organizations.get(event.organizationId())));
        } catch (ApiException e) {
            if (GONE.contains(e.code())) {
                return Optional.empty();
            }
            throw e;
        }
    }

    private static String truncate(String error) {
        return error.length() <= MAX_ERROR_LENGTH ? error : error.substring(0, MAX_ERROR_LENGTH - 1) + "…";
    }

    private record Content(Event event, Organization organization) {
    }
}
