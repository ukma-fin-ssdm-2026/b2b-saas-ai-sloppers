package ua.edu.ukma.community.subscription;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import ua.edu.ukma.community.event.Event;
import ua.edu.ukma.community.event.EventStatus;
import ua.edu.ukma.community.event.JdbcEventRepository;
import ua.edu.ukma.community.organization.JdbcOrganizationRepository;
import ua.edu.ukma.community.support.MutableClock;
import ua.edu.ukma.community.support.TestDatabase;
import ua.edu.ukma.community.support.TestFixtures;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.stream.IntStream;

import static org.assertj.core.api.Assertions.assertThat;

/** Черга листів (R6) на справжньому PostgreSQL: ідемпотентна постановка, атомарне забирання, каскад. */
@Tag("integration")
@DisplayName("JdbcAnnouncementRepository на PostgreSQL")
class JdbcAnnouncementRepositoryTest {

    private MutableClock clock;
    private JdbcEventRepository events;
    private JdbcAnnouncementRepository queue;
    private Event event;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        JdbcClient jdbc = JdbcClient.create(TestDatabase.dataSource());
        clock = MutableClock.startingAtFixtureNow();
        JdbcOrganizationRepository organizations = new JdbcOrganizationRepository(jdbc,
                new DataSourceTransactionManager(TestDatabase.dataSource()), clock);
        UUID orgId = organizations.save(TestFixtures.organization(UUID.randomUUID(), "Клуб", "club", List.of()))
                .id();
        events = new JdbcEventRepository(jdbc, clock);
        event = events.save(TestFixtures.event(orgId, EventStatus.PUBLISHED, true, now().plusDays(1)));
        queue = new JdbcAnnouncementRepository(jdbc, clock);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private OffsetDateTime lease() {
        return now().plusMinutes(10);
    }

    @Test
    @DisplayName("повторна постановка того самого листа нічого не додає")
    void enqueueIsIdempotent() {
        assertThat(queue.enqueue(event.id(), List.of("a@ukma.edu.ua", "b@ukma.edu.ua"), now())).isEqualTo(2);
        assertThat(queue.enqueue(event.id(), List.of("a@ukma.edu.ua", "c@ukma.edu.ua"), now())).isEqualTo(1);

        Announcement a = queue.findByEventAndEmail(event.id(), "a@ukma.edu.ua").orElseThrow();
        assertThat(a.status()).isEqualTo(AnnouncementStatus.PENDING);
        assertThat(a.attempts()).isZero();
        assertThat(a.nextAttemptAt()).isEqualTo(now());
    }

    @Test
    @DisplayName("claimDue забирає лише належні PENDING, рахує спробу й відкладає до кінця оренди")
    void claimDue() {
        queue.enqueue(event.id(), List.of("a@ukma.edu.ua", "b@ukma.edu.ua"), now());
        Announcement later = queue.findByEventAndEmail(event.id(), "b@ukma.edu.ua").orElseThrow();
        queue.update(later.retryAt(now().plusMinutes(5), "421", now()));

        List<Announcement> claimed = queue.claimDue(now(), lease(), 10);

        assertThat(claimed).singleElement().satisfies(a -> {
            assertThat(a.email()).isEqualTo("a@ukma.edu.ua");
            assertThat(a.attempts()).isEqualTo(1);
            assertThat(a.nextAttemptAt()).isEqualTo(lease());
        });
        assertThat(queue.claimDue(now(), lease(), 10)).as("уже в роботі").isEmpty();

        queue.update(claimed.getFirst().sent(now()));
        clock.advance(Duration.ofHours(1));

        assertThat(queue.claimDue(now(), lease(), 10)).extracting(Announcement::email)
                .containsExactly("b@ukma.edu.ua");
        assertThat(queue.findByEventAndEmail(event.id(), "a@ukma.edu.ua").orElseThrow().status())
                .isEqualTo(AnnouncementStatus.SENT);
    }

    @Test
    @DisplayName("кілька воркерів одночасно (FOR UPDATE SKIP LOCKED): кожен лист забирає рівно один")
    void concurrentClaimsAreDisjoint() {
        List<String> emails = IntStream.range(0, 40).mapToObj(i -> "u" + i + "@ukma.edu.ua").toList();
        queue.enqueue(event.id(), emails, now());
        CountDownLatch start = new CountDownLatch(1);

        List<CompletableFuture<List<Announcement>>> workers = new ArrayList<>();
        for (int i = 0; i < 4; i++) {
            workers.add(CompletableFuture.supplyAsync(() -> {
                await(start);
                List<Announcement> mine = new ArrayList<>();
                List<Announcement> batch;
                do {
                    batch = queue.claimDue(now(), lease(), 7);
                    mine.addAll(batch);
                } while (!batch.isEmpty());
                return mine;
            }));
        }
        start.countDown();

        List<String> claimed = workers.stream().flatMap(w -> w.join().stream()).map(Announcement::email).toList();
        assertThat(claimed).hasSize(emails.size()).doesNotHaveDuplicates();
    }

    @Test
    @DisplayName("видалення події прибирає її листи каскадом")
    void eventDeletionCascades() {
        queue.enqueue(event.id(), List.of("a@ukma.edu.ua"), now());

        events.deleteByOrganizationId(event.organizationId());

        assertThat(queue.findByEventAndEmail(event.id(), "a@ukma.edu.ua")).isEmpty();
    }

    private static void await(CountDownLatch latch) {
        try {
            latch.await();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
