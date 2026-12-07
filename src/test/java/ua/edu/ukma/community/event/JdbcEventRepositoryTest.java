package ua.edu.ukma.community.event;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import ua.edu.ukma.community.organization.JdbcOrganizationRepository;
import ua.edu.ukma.community.organization.Organization;
import ua.edu.ukma.community.scraper.JdbcSourceRepository;
import ua.edu.ukma.community.scraper.ScraperSource;
import ua.edu.ukma.community.scraper.SourceType;
import ua.edu.ukma.community.support.MutableClock;
import ua.edu.ukma.community.support.TestDatabase;
import ua.edu.ukma.community.support.TestFixtures;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static ua.edu.ukma.community.support.TestFixtures.SOURCE_ID;

/**
 * SQL подій на справжньому PostgreSQL з усіма міграціями (див. {@link TestDatabase}). Саме непротестований
 * SQL цього репозиторію дав інцидент #110: у запиті дайджесту зник пробіл перед {@code FROM}, і {@code /events}
 * понад 6 діб віддавав 500, хоча CI був зелений (DORA, план покращень, п. 7). Тепер кожен запит, зокрема
 * дайджест з усіма комбінаціями {@code null}-фільтрів, виконується на справжній базі.
 */
@Tag("integration")
@DisplayName("JdbcEventRepository на PostgreSQL")
class JdbcEventRepositoryTest {

    private MutableClock clock;
    private JdbcOrganizationRepository organizations;
    private JdbcEventRepository events;
    private UUID orgId;
    private UUID otherOrgId;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        JdbcClient jdbc = JdbcClient.create(TestDatabase.dataSource());
        clock = MutableClock.startingAtFixtureNow();
        organizations = new JdbcOrganizationRepository(jdbc,
                new DataSourceTransactionManager(TestDatabase.dataSource()), clock);
        events = new JdbcEventRepository(jdbc, clock);
        orgId = organization("debate-club");
        otherOrgId = organization("coding-club");
        // event.source_id — зовнішній ключ на scraper_source (V11), тож пости скрейпера мають реальне джерело
        new JdbcSourceRepository(jdbc, clock).save(new ScraperSource(SOURCE_ID, orgId, SourceType.INSTAGRAM,
                "https://www.instagram.com/debate.club/", true, null, null, null, now(), now()));
    }

    private UUID organization(String slug) {
        Organization saved = organizations.save(
                TestFixtures.organization(UUID.randomUUID(), "Клуб " + slug, slug, List.of()));
        return saved.id();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private Event event(UUID organizationId, EventStatus status, OffsetDateTime startsAt) {
        return events.save(TestFixtures.event(organizationId, status, true, startsAt));
    }

    private Event scraped(String postId) {
        OffsetDateTime created = now().minusDays(1);
        // до 25.10, коли Київ переходить на +02:00: OffsetDateTime.equals порівнює й зсув
        return new Event(UUID.randomUUID(), orgId, "Турнір", null, now().plusDays(2), null,
                "https://www.instagram.com/p/" + postId + "/", null, SOURCE_ID, postId, EventStatus.PENDING, false,
                created, created);
    }

    @Test
    @DisplayName("findPublishedBetween виконується без SQL-помилки (пробіл перед FROM)")
    void findPublishedBetweenSqlIsValid() {
        Event upcoming = event(orgId, EventStatus.PUBLISHED, now().plusDays(1));
        event(orgId, EventStatus.PENDING, now().plusDays(2));
        event(orgId, EventStatus.PUBLISHED, now().minusDays(1));

        List<Event> found = events.findPublishedBetween(orgId, now(), null);

        assertThat(found).extracting(Event::id).containsExactly(upcoming.id());
    }

    @Test
    @DisplayName("зберігає й читає всі поля, зокрема null, з часом у поясі годинника")
    void roundTrip() {
        Event full = event(orgId, EventStatus.PUBLISHED, now().plusDays(1));
        Event sparse = events.save(scraped("post-1"));

        assertThat(events.findById(full.id())).contains(full);
        assertThat(events.findById(sparse.id())).contains(sparse);
        assertThat(events.findById(UUID.randomUUID())).isEmpty();
        assertThat(events.findAll()).containsExactlyInAnyOrder(full, sparse);
    }

    @Test
    @DisplayName("повторне збереження оновлює вміст і статус, але не організацію, джерело й час створення")
    void upsertKeepsIdentityFields() {
        Event original = events.save(scraped("post-1"));
        Event edited = new Event(original.id(), otherOrgId, "Нова назва", "Опис", original.startsAt().plusHours(2),
                "Корпус 1", "https://example.com/new", "https://example.com/poster.png", UUID.randomUUID(),
                "інший-пост", EventStatus.PUBLISHED, true, now(), now());

        events.save(edited);

        assertThat(events.findById(original.id())).contains(new Event(original.id(), orgId, "Нова назва", "Опис",
                original.startsAt().plusHours(2), "Корпус 1", "https://example.com/new",
                "https://example.com/poster.png", SOURCE_ID, "post-1", EventStatus.PUBLISHED, true,
                original.createdAt(), now()));
    }

    @Test
    @DisplayName("дайджест: лише PUBLISHED, from включно, to — ні")
    void findPublishedBetweenBounds() {
        OffsetDateTime from = now().plusDays(1);
        OffsetDateTime to = now().plusDays(3);
        Event atFrom = event(orgId, EventStatus.PUBLISHED, from);
        Event inside = event(orgId, EventStatus.PUBLISHED, from.plusHours(5));
        event(orgId, EventStatus.PUBLISHED, to);
        event(orgId, EventStatus.PUBLISHED, from.minusSeconds(1));
        event(orgId, EventStatus.PENDING, from.plusHours(1));
        event(orgId, EventStatus.UNPUBLISHED, from.plusHours(2));
        event(orgId, EventStatus.REJECTED, from.plusHours(3));

        assertThat(events.findPublishedBetween(null, from, to)).containsExactlyInAnyOrder(atFrom, inside);
    }

    @Test
    @DisplayName("to = null і organizationId = null — діапазон відкритий, організації всі")
    void nullFiltersMeanNoFilter() {
        Event ours = event(orgId, EventStatus.PUBLISHED, now().plusDays(1));
        Event theirs = event(otherOrgId, EventStatus.PUBLISHED, now().plusYears(1));

        assertThat(events.findPublishedBetween(null, now(), null)).containsExactlyInAnyOrder(ours, theirs);
        assertThat(events.findPublishedBetween(orgId, now(), null)).containsExactly(ours);
        assertThat(events.findPublishedBetween(otherOrgId, now(), now().plusDays(2))).isEmpty();
    }

    @Test
    @DisplayName("пост скрейпера знаходиться за (джерело, id поста); повтор того самого поста відхиляє БД")
    void findBySourcePostAndUniqueness() {
        Event saved = events.save(scraped("post-1"));

        assertThat(events.findBySourcePost(SOURCE_ID, "post-1")).contains(saved);
        assertThat(events.findBySourcePost(SOURCE_ID, "post-2")).isEmpty();
        assertThat(events.findBySourcePost(UUID.randomUUID(), "post-1")).isEmpty();
        assertThatThrownBy(() -> events.save(scraped("post-1")))
                .isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("ручні події (без джерела) не конфліктують між собою через UNIQUE (source_id, external_post_id)")
    void manualEventsDoNotCollide() {
        event(orgId, EventStatus.PUBLISHED, now().plusDays(1));
        event(orgId, EventStatus.PUBLISHED, now().plusDays(1));

        assertThat(events.findByOrganizationId(orgId)).hasSize(2);
    }

    @Test
    @DisplayName("findByOrganizationId повертає всі статуси лише своєї організації")
    void findByOrganizationId() {
        Event published = event(orgId, EventStatus.PUBLISHED, now().plusDays(1));
        Event pending = event(orgId, EventStatus.PENDING, now().minusDays(1));
        event(otherOrgId, EventStatus.PUBLISHED, now().plusDays(1));

        assertThat(events.findByOrganizationId(orgId)).containsExactlyInAnyOrder(published, pending);
    }

    @Test
    @DisplayName("deleteByOrganizationId видаляє лише події цієї організації; видалення організації — каскадом")
    void deletion() {
        event(orgId, EventStatus.PUBLISHED, now().plusDays(1));
        Event theirs = event(otherOrgId, EventStatus.PUBLISHED, now().plusDays(1));

        events.deleteByOrganizationId(orgId);

        assertThat(events.findAll()).containsExactly(theirs);

        organizations.deleteById(otherOrgId);

        assertThat(events.findAll()).isEmpty();
    }
}
