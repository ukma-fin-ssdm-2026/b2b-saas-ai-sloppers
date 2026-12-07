package ua.edu.ukma.community.organization;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import ua.edu.ukma.community.support.MutableClock;
import ua.edu.ukma.community.support.TestDatabase;
import ua.edu.ukma.community.support.TestFixtures;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * SQL організацій на справжньому PostgreSQL з міграціями V1–V10 (див. {@link TestDatabase}): теги
 * через словник {@code tag}, архівування й атомарність збереження. Раніше цей SQL не виконувався
 * в жодному тесті (див. DORA, план покращень, п. 7).
 */
@Tag("integration")
@DisplayName("JdbcOrganizationRepository на PostgreSQL")
class JdbcOrganizationRepositoryTest {

    private MutableClock clock;
    private JdbcClient jdbc;
    private JdbcOrganizationRepository organizations;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        jdbc = JdbcClient.create(TestDatabase.dataSource());
        clock = MutableClock.startingAtFixtureNow();
        organizations = new JdbcOrganizationRepository(jdbc,
                new DataSourceTransactionManager(TestDatabase.dataSource()), clock);
    }

    private Organization club(String slug, List<String> tags) {
        return TestFixtures.organization(UUID.randomUUID(), "Клуб " + slug, slug, tags);
    }

    private long count(String table) {
        return jdbc.sql("SELECT count(*) FROM " + table).query(Long.class).single();
    }

    @Test
    @DisplayName("зберігає й читає всі поля: теги за абеткою, час у поясі годинника")
    void roundTrip() {
        Organization saved = organizations.save(club("debate-club", List.of("публічні виступи", "дебати")));

        Organization loaded = organizations.findById(saved.id()).orElseThrow();

        assertThat(loaded).isEqualTo(saved);
        assertThat(loaded.tags()).containsExactly("дебати", "публічні виступи");
        assertThat(organizations.findBySlug("debate-club")).contains(saved);
        assertThat(organizations.findAll()).containsExactly(saved);
    }

    @Test
    @DisplayName("без тегів — порожній список, а не null")
    void noTags() {
        Organization saved = organizations.save(club("chess", List.of()));

        assertThat(organizations.findById(saved.id()).orElseThrow().tags()).isEmpty();
    }

    @Test
    @DisplayName("однаковий тег у двох організацій — один рядок у словнику")
    void tagDictionaryIsShared() {
        organizations.save(club("debate-club", List.of("дебати", "ігри")));
        organizations.save(club("game-club", List.of("ігри")));

        assertThat(count("tag")).isEqualTo(2);
        assertThat(count("organization_tag")).isEqualTo(3);
    }

    @Test
    @DisplayName("FR-039: findIdsByTag повертає організації з тегом, зокрема архівовані")
    void findIdsByTag() {
        Organization debate = organizations.save(club("debate-club", List.of("дебати", "ігри")));
        Organization games = organizations.save(club("game-club", List.of("ігри"))
                .archived(OffsetDateTime.now(clock)));
        organizations.save(club("chess", List.of()));

        assertThat(organizations.findIdsByTag("ігри")).containsExactlyInAnyOrder(debate.id(), games.id());
        assertThat(organizations.findIdsByTag("дебати")).containsExactly(debate.id());
        assertThat(organizations.findIdsByTag("шахи")).isEmpty();
    }

    @Test
    @DisplayName("повторне збереження замінює набір тегів; видалені зв'язки зникають, словник лишається")
    void saveReplacesTags() {
        Organization saved = organizations.save(club("debate-club", List.of("дебати", "ігри")));

        organizations.save(new Organization(saved.id(), saved.name(), saved.slug(), saved.description(),
                List.of("ігри", "риторика"), saved.instagramHandle(), saved.contactEmail(), saved.logoUrl(),
                saved.autoPublish(), saved.archivedAt(), saved.createdAt(), saved.updatedAt()));

        assertThat(organizations.findById(saved.id()).orElseThrow().tags()).containsExactly("ігри", "риторика");
        assertThat(count("organization_tag")).isEqualTo(2);
        assertThat(count("tag")).isEqualTo(3);
    }

    @Test
    @DisplayName("FR-015: archivedAt зберігається, findArchivedIds повертає лише архівовані")
    void archiveRoundTrip() {
        Organization active = organizations.save(club("active-club", List.of()));
        Organization archived = organizations.save(club("old-club", List.of("ігри"))
                .archived(OffsetDateTime.now(clock)));

        assertThat(organizations.findById(archived.id()).orElseThrow().archivedAt())
                .isEqualTo(OffsetDateTime.now(clock));
        assertThat(organizations.findArchivedIds()).containsExactly(archived.id());

        organizations.save(archived.restored(OffsetDateTime.now(clock)));

        assertThat(organizations.findArchivedIds()).isEmpty();
        assertThat(organizations.findById(active.id()).orElseThrow().isArchived()).isFalse();
    }

    @Test
    @DisplayName("видалення організації прибирає її зв'язки з тегами каскадом")
    void deleteCascadesTagLinks() {
        Organization saved = organizations.save(club("debate-club", List.of("дебати")));

        assertThat(organizations.deleteById(saved.id())).isTrue();

        assertThat(count("organization_tag")).isZero();
        assertThat(count("tag")).isEqualTo(1);
        assertThat(organizations.deleteById(saved.id())).isFalse();
    }

    @Test
    @DisplayName("existsBySlug виключає організацію з excludedId")
    void existsBySlug() {
        Organization saved = organizations.save(club("debate-club", List.of()));

        assertThat(organizations.existsBySlug("debate-club", null)).isTrue();
        assertThat(organizations.existsBySlug("debate-club", saved.id())).isFalse();
        assertThat(organizations.existsBySlug("chess", null)).isFalse();
    }

    @Test
    @DisplayName("організація й теги зберігаються атомарно: збій на тегу відкочує й саму організацію")
    void saveIsAtomic() {
        // сервіс однолітерний тег не пропустить; тут перевіряємо, що CHECK у БД відкочує всю транзакцію
        Organization broken = club("broken-club", List.of("дебати", "x"));

        assertThatThrownBy(() -> organizations.save(broken)).isInstanceOf(DataIntegrityViolationException.class);

        assertThat(organizations.findById(broken.id())).isEmpty();
        assertThat(count("tag")).isZero();
    }
}
