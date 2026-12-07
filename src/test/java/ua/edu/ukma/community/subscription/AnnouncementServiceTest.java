package ua.edu.ukma.community.subscription;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mail.MailSendException;
import ua.edu.ukma.community.event.Event;
import ua.edu.ukma.community.event.EventCreateRequest;
import ua.edu.ukma.community.event.EventService;
import ua.edu.ukma.community.event.InMemoryEventRepository;
import ua.edu.ukma.community.organization.InMemoryOrganizationRepository;
import ua.edu.ukma.community.organization.Organization;
import ua.edu.ukma.community.organization.OrganizationService;
import ua.edu.ukma.community.support.MutableClock;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.CompletableFuture;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static ua.edu.ukma.community.organization.InMemoryOrganizationRepository.DEBATE_CLUB_ID;

/** R6: лист, що не пішов, повторюється з наростаючою паузою, а не губиться. */
@DisplayName("AnnouncementService: черга листів з повторними спробами (R6)")
class AnnouncementServiceTest {

    private static final String FIRST = "first@ukma.edu.ua";
    private static final String SECOND = "second@ukma.edu.ua";

    private MutableClock clock;
    private InMemoryAnnouncementRepository queue;
    private EventService events;
    private FlakyMailer mailer;
    private AnnouncementService service;
    private Event event;

    /** Поштовий сервер, що відмовляє адресі задану кількість разів, а потім приймає. */
    static class FlakyMailer implements EventAnnouncementMailer {
        final Map<String, Integer> failuresLeft = new HashMap<>();
        final List<String> delivered = Collections.synchronizedList(new ArrayList<>());

        @Override
        public synchronized void sendNewEvent(String email, Organization organization, Event event) {
            int left = failuresLeft.getOrDefault(email, 0);
            if (left > 0) {
                failuresLeft.put(email, left - 1);
                throw new MailSendException("421 too many messages");
            }
            delivered.add(email);
        }
    }

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAtFixtureNow();
        OrganizationService organizations = new OrganizationService(new InMemoryOrganizationRepository(clock),
                e -> {
                }, clock);
        events = new EventService(new InMemoryEventRepository(clock), organizations, e -> {
        }, clock);
        SubscriptionRepository subscriptions = mock(SubscriptionRepository.class);
        when(subscriptions.findActiveSubscriberEmails(DEBATE_CLUB_ID)).thenReturn(List.of(FIRST, SECOND));
        queue = new InMemoryAnnouncementRepository();
        mailer = new FlakyMailer();
        service = new AnnouncementService(queue, subscriptions, events, organizations, mailer, clock);
        event = events.create(DEBATE_CLUB_ID,
                new EventCreateRequest("Турнір", null, OffsetDateTime.now(clock).plusDays(3), "Корпус 1", null));
    }

    private Announcement stored(String email) {
        return queue.findByEventAndEmail(event.id(), email).orElseThrow();
    }

    @Test
    @DisplayName("кожен підписник отримує лист один раз, навіть якщо подію опублікували повторно")
    void deliversOncePerSubscriber() {
        assertThat(service.enqueue(event)).isEqualTo(2);
        assertThat(service.deliverDue()).isEqualTo(2);

        assertThat(service.enqueue(event)).isZero();
        assertThat(service.deliverDue()).isZero();

        assertThat(mailer.delivered).containsExactlyInAnyOrder(FIRST, SECOND);
        assertThat(stored(FIRST).status()).isEqualTo(AnnouncementStatus.SENT);
    }

    @Test
    @DisplayName("SMTP відмовив одному адресату: решта отримала лист, а йому лист піде через хвилину")
    void failedMailIsRetriedAfterBackoff() {
        mailer.failuresLeft.put(FIRST, 1);
        service.enqueue(event);

        service.deliverDue();

        Announcement waiting = stored(FIRST);
        assertThat(mailer.delivered).containsExactly(SECOND);
        assertThat(waiting.status()).isEqualTo(AnnouncementStatus.PENDING);
        assertThat(waiting.attempts()).isEqualTo(1);
        assertThat(waiting.nextAttemptAt()).isEqualTo(OffsetDateTime.now(clock).plusMinutes(1));
        assertThat(waiting.lastError()).contains("421 too many messages");

        clock.advance(Duration.ofSeconds(59));
        assertThat(service.deliverDue()).as("ще зарано").isZero();

        clock.advance(Duration.ofSeconds(1));
        assertThat(service.deliverDue()).isEqualTo(1);
        assertThat(mailer.delivered).containsExactly(SECOND, FIRST);
        assertThat(stored(FIRST).status()).isEqualTo(AnnouncementStatus.SENT);
        assertThat(stored(FIRST).lastError()).isNull();
    }

    @Test
    @DisplayName("п'ять невдалих спроб з паузами 1 хв, 5 хв, 30 хв, 2 год — і лист FAILED, більше не пробує")
    void givesUpAfterMaxAttempts() {
        mailer.failuresLeft.put(FIRST, Integer.MAX_VALUE);
        service.enqueue(event);
        service.deliverDue();

        for (Duration pause : AnnouncementService.BACKOFF) {
            assertThat(stored(FIRST).nextAttemptAt()).isEqualTo(OffsetDateTime.now(clock).plus(pause));
            clock.advance(pause);
            service.deliverDue();
        }

        Announcement failed = stored(FIRST);
        assertThat(failed.status()).isEqualTo(AnnouncementStatus.FAILED);
        assertThat(failed.attempts()).isEqualTo(AnnouncementService.MAX_ATTEMPTS);

        clock.advance(Duration.ofDays(1));
        service.deliverDue();
        assertThat(stored(FIRST).attempts()).isEqualTo(AnnouncementService.MAX_ATTEMPTS);
    }

    @Test
    @DisplayName("подію зняли з публікації до повтору — лист скасовано, підписник його не отримає")
    void unpublishedEventCancelsPendingMail() {
        mailer.failuresLeft.put(FIRST, 1);
        service.enqueue(event);
        service.deliverDue();

        events.unpublish(event.id());
        clock.advance(Duration.ofMinutes(1));
        service.deliverDue();

        assertThat(stored(FIRST).status()).isEqualTo(AnnouncementStatus.CANCELLED);
        assertThat(mailer.delivered).containsExactly(SECOND);
    }

    @Test
    @DisplayName("воркер упав посеред відправки: лист чекає до кінця оренди, потім його забирає інший")
    void crashedWorkerLeaseExpires() {
        service.enqueue(event);
        // «воркер» забрав листи й зник, не записавши результат
        queue.claimDue(OffsetDateTime.now(clock), OffsetDateTime.now(clock).plus(AnnouncementService.LEASE), 10);

        assertThat(service.deliverDue()).isZero();

        clock.advance(AnnouncementService.LEASE);
        assertThat(service.deliverDue()).isEqualTo(2);
        assertThat(stored(FIRST).attempts()).isEqualTo(2);
    }

    @Test
    @DisplayName("два воркери одночасно: кожен лист іде рівно один раз")
    void concurrentWorkersDoNotDoubleSend() {
        service.enqueue(event);

        CompletableFuture<Integer> one = CompletableFuture.supplyAsync(service::deliverDue);
        CompletableFuture<Integer> two = CompletableFuture.supplyAsync(service::deliverDue);

        assertThat(one.join() + two.join()).isEqualTo(2);
        assertThat(mailer.delivered).containsExactlyInAnyOrder(FIRST, SECOND);
    }
}
