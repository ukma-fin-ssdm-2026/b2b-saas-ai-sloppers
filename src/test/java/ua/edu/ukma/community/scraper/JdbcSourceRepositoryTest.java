package ua.edu.ukma.community.scraper;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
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
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Джерела на справжньому PostgreSQL з міграцією V11: унікальність акаунта, каскади, зв'язок з подіями. */
@Tag("integration")
@DisplayName("JdbcSourceRepository на PostgreSQL")
class JdbcSourceRepositoryTest {

    private MutableClock clock;
    private JdbcClient jdbc;
    private JdbcOrganizationRepository organizations;
    private JdbcSourceRepository sources;
    private UUID orgId;
    private UUID otherOrgId;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        jdbc = JdbcClient.create(TestDatabase.dataSource());
        clock = MutableClock.startingAtFixtureNow();
        organizations = new JdbcOrganizationRepository(jdbc,
                new DataSourceTransactionManager(TestDatabase.dataSource()), clock);
        sources = new JdbcSourceRepository(jdbc, clock);
        orgId = organization("debate-club");
        otherOrgId = organization("coding-club");
    }

    private UUID organization(String slug) {
        return organizations.save(TestFixtures.organization(UUID.randomUUID(), "Клуб " + slug, slug, List.of()))
                .id();
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    private ScraperSource source(UUID organizationId, String username) {
        return new ScraperSource(UUID.randomUUID(), organizationId, SourceType.INSTAGRAM,
                new InstagramAccount(username).profileUrl(), true, null, null, null, now(), now());
    }

    @Test
    @DisplayName("зберігає й читає всі поля; повторне збереження оновлює стан і результат запуску")
    void roundTripAndRunUpdate() {
        ScraperSource saved = sources.save(source(orgId, "ukma.debate"));

        assertThat(sources.findById(saved.id())).contains(saved);
        assertThat(sources.findByOrganizationId(orgId)).containsExactly(saved);
        assertThat(sources.existsByTypeAndUrl(SourceType.INSTAGRAM, saved.url())).isTrue();
        assertThat(sources.existsByTypeAndUrl(SourceType.INSTAGRAM, "https://www.instagram.com/other/")).isFalse();

        clock.advance(Duration.ofHours(1));
        ScraperSource failed = sources.save(saved.withEnabled(false, now()).withRun(RunStatus.FAILED,
                "Акаунт приватний", now()));

        assertThat(sources.findById(saved.id())).contains(failed);
        assertThat(sources.findEnabled()).isEmpty();
    }

    @Test
    @DisplayName("той самий акаунт удруге (навіть в іншій організації) відхиляє БД → SOURCE_ALREADY_EXISTS у R11")
    void accountIsUnique() {
        sources.save(source(orgId, "ukma.debate"));

        assertThatThrownBy(() -> sources.save(source(otherOrgId, "ukma.debate")))
                .isInstanceOf(DataIntegrityViolationException.class)
                .hasMessageContaining("scraper_source_url_key");
    }

    @Test
    @DisplayName("час запуску без статусу (чи навпаки) не пропускає CHECK")
    void runFieldsGoTogether() {
        ScraperSource broken = new ScraperSource(UUID.randomUUID(), orgId, SourceType.INSTAGRAM,
                "https://www.instagram.com/ukma.debate/", true, now(), null, null, now(), now());

        assertThatThrownBy(() -> sources.save(broken)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("FR-022: видалення джерела лишає зібрані події, лише відв'язує їх від джерела")
    void deletingSourceKeepsEvents() {
        ScraperSource source = sources.save(source(orgId, "ukma.debate"));
        JdbcEventRepository events = new JdbcEventRepository(jdbc, clock);
        Event scraped = events.save(new Event(UUID.randomUUID(), orgId, "Турнір", null, now().plusDays(2), null,
                "https://www.instagram.com/p/abc/", null, source.id(), "abc", EventStatus.PUBLISHED, false,
                now(), now()));

        assertThat(sources.deleteById(source.id())).isTrue();

        Event kept = events.findById(scraped.id()).orElseThrow();
        assertThat(kept.sourceId()).isNull();
        assertThat(kept.externalPostId()).isEqualTo("abc");
        assertThat(sources.deleteById(source.id())).isFalse();
    }

    @Test
    @DisplayName("подія не може посилатися на неіснуюче джерело (зовнішній ключ V11)")
    void eventSourceMustExist() {
        JdbcEventRepository events = new JdbcEventRepository(jdbc, clock);
        Event orphan = new Event(UUID.randomUUID(), orgId, "Турнір", null, now().plusDays(2), null, null, null,
                UUID.randomUUID(), "abc", EventStatus.PENDING, false, now(), now());

        assertThatThrownBy(() -> events.save(orphan)).isInstanceOf(DataIntegrityViolationException.class);
    }

    @Test
    @DisplayName("видалення організації прибирає її джерела каскадом; deleteByOrganizationId — лише свої")
    void organizationCascade() {
        sources.save(source(orgId, "ukma.debate"));
        ScraperSource coding = sources.save(source(otherOrgId, "ukma.coding"));
        ScraperSource codingEvents = sources.save(source(otherOrgId, "ukma.coding.events"));

        organizations.deleteById(orgId);

        assertThat(sources.findEnabled()).containsExactlyInAnyOrder(coding, codingEvents);

        sources.deleteByOrganizationId(otherOrgId);

        assertThat(sources.findEnabled()).isEmpty();
    }
}
