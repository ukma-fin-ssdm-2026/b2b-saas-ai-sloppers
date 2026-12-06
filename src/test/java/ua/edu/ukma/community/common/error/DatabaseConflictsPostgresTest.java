package ua.edu.ukma.community.common.error;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DataSourceTransactionManager;
import ua.edu.ukma.community.auth.JdbcUserRepository;
import ua.edu.ukma.community.auth.User;
import ua.edu.ukma.community.auth.UserStatus;
import ua.edu.ukma.community.organization.JdbcOrganizationRepository;
import ua.edu.ukma.community.subscription.JdbcSubscriptionRepository;
import ua.edu.ukma.community.support.MutableClock;
import ua.edu.ukma.community.support.TestDatabase;
import ua.edu.ukma.community.support.TestFixtures;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * R11 на справжньому PostgreSQL: розбір імені обмеження спирається на текст помилки драйвера, тож перевіряємо
 * його на тих самих винятках, що прийдуть у продакшені, а не на зібраних вручну.
 */
@Tag("integration")
@DisplayName("DatabaseConflicts: справжні порушення обмежень PostgreSQL")
class DatabaseConflictsPostgresTest {

    private MutableClock clock;
    private JdbcOrganizationRepository organizations;
    private JdbcUserRepository users;
    private JdbcSubscriptionRepository subscriptions;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        JdbcClient jdbc = JdbcClient.create(TestDatabase.dataSource());
        clock = MutableClock.startingAtFixtureNow();
        organizations = new JdbcOrganizationRepository(jdbc,
                new DataSourceTransactionManager(TestDatabase.dataSource()), clock);
        users = new JdbcUserRepository(jdbc, clock);
        subscriptions = new JdbcSubscriptionRepository(jdbc);
    }

    private User user(String email) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        return new User(UUID.randomUUID(), email, "hash", UserStatus.ACTIVE, false, null, now, now);
    }

    private static DatabaseConflicts.Conflict conflictOf(Runnable action) {
        try {
            action.run();
        } catch (DataIntegrityViolationException ex) {
            return DatabaseConflicts.of(DatabaseConflicts.constraintName(ex).orElse(null));
        }
        throw new AssertionError("очікувалося порушення обмеження БД");
    }

    @Test
    @DisplayName("slug, який зайняв інший под між перевіркою й записом → SLUG_ALREADY_EXISTS")
    void duplicateSlug() {
        organizations.save(TestFixtures.organization(UUID.randomUUID(), "Клуб", "debate-club", List.of()));

        DatabaseConflicts.Conflict conflict = conflictOf(() -> organizations.save(
                TestFixtures.organization(UUID.randomUUID(), "Інший клуб", "debate-club", List.of())));

        assertThat(conflict.code()).isEqualTo(ErrorCode.SLUG_ALREADY_EXISTS);
    }

    @Test
    @DisplayName("пошта, зареєстрована паралельно → EMAIL_ALREADY_REGISTERED")
    void duplicateEmail() {
        users.save(user("student@ukma.edu.ua"));

        DatabaseConflicts.Conflict conflict = conflictOf(() -> users.save(user("student@ukma.edu.ua")));

        assertThat(conflict.code()).isEqualTo(ErrorCode.EMAIL_ALREADY_REGISTERED);
    }

    @Test
    @DisplayName("підписка на щойно видалену організацію (зовнішній ключ) → загальний CONFLICT")
    void foreignKey() {
        User alice = users.save(user("alice@ukma.edu.ua"));

        DatabaseConflicts.Conflict conflict = conflictOf(() -> subscriptions.subscribe(UUID.randomUUID(), alice.id()));

        assertThat(conflict).isEqualTo(DatabaseConflicts.GENERIC);
    }
}
