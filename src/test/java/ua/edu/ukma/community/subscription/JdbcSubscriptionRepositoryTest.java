package ua.edu.ukma.community.subscription;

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
import ua.edu.ukma.community.support.MutableClock;
import ua.edu.ukma.community.support.TestDatabase;
import ua.edu.ukma.community.support.TestFixtures;

import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/** Підписки на анонси організацій на справжньому PostgreSQL: ідемпотентність, відбір адрес, каскади. */
@Tag("integration")
@DisplayName("JdbcSubscriptionRepository на PostgreSQL")
class JdbcSubscriptionRepositoryTest {

    private JdbcClient jdbc;
    private MutableClock clock;
    private JdbcUserRepository users;
    private JdbcOrganizationRepository organizations;
    private JdbcSubscriptionRepository subscriptions;
    private UUID orgId;
    private UUID otherOrgId;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        jdbc = JdbcClient.create(TestDatabase.dataSource());
        clock = MutableClock.startingAtFixtureNow();
        users = new JdbcUserRepository(jdbc, clock);
        organizations = new JdbcOrganizationRepository(jdbc,
                new DataSourceTransactionManager(TestDatabase.dataSource()), clock);
        subscriptions = new JdbcSubscriptionRepository(jdbc);
        orgId = organization("debate-club");
        otherOrgId = organization("coding-club");
    }

    private UUID organization(String slug) {
        return organizations.save(TestFixtures.organization(UUID.randomUUID(), "Клуб " + slug, slug, List.of()))
                .id();
    }

    private User user(String email, UserStatus status) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        return users.save(new User(UUID.randomUUID(), email, "hash", status, false, null, now, now));
    }

    private long rows() {
        return jdbc.sql("SELECT count(*) FROM organization_subscription").query(Long.class).single();
    }

    @Test
    @DisplayName("subscribe → exists; повторна підписка не дублює рядок і не падає")
    void subscribeIsIdempotent() {
        User alice = user("alice@ukma.edu.ua", UserStatus.ACTIVE);

        assertThat(subscriptions.exists(orgId, alice.id())).isFalse();

        subscriptions.subscribe(orgId, alice.id());
        subscriptions.subscribe(orgId, alice.id());

        assertThat(subscriptions.exists(orgId, alice.id())).isTrue();
        assertThat(subscriptions.exists(otherOrgId, alice.id())).isFalse();
        assertThat(rows()).isEqualTo(1);
    }

    @Test
    @DisplayName("unsubscribe прибирає лише цю підписку; відписка без підписки — не помилка")
    void unsubscribe() {
        User alice = user("alice@ukma.edu.ua", UserStatus.ACTIVE);
        subscriptions.subscribe(orgId, alice.id());
        subscriptions.subscribe(otherOrgId, alice.id());

        subscriptions.unsubscribe(orgId, alice.id());
        subscriptions.unsubscribe(orgId, alice.id());

        assertThat(subscriptions.exists(orgId, alice.id())).isFalse();
        assertThat(subscriptions.exists(otherOrgId, alice.id())).isTrue();
    }

    @Test
    @DisplayName("анонс іде лише активним підписникам цієї організації: заблоковані й непідтверджені — ні")
    void activeSubscriberEmails() {
        User active = user("active@ukma.edu.ua", UserStatus.ACTIVE);
        User blocked = user("blocked@ukma.edu.ua", UserStatus.BLOCKED);
        User pending = user("pending@ukma.edu.ua", UserStatus.PENDING);
        User elsewhere = user("elsewhere@ukma.edu.ua", UserStatus.ACTIVE);
        for (User u : List.of(active, blocked, pending)) {
            subscriptions.subscribe(orgId, u.id());
        }
        subscriptions.subscribe(otherOrgId, elsewhere.id());

        assertThat(subscriptions.findActiveSubscriberEmails(orgId)).containsExactly("active@ukma.edu.ua");
        assertThat(subscriptions.findActiveSubscriberEmails(UUID.randomUUID())).isEmpty();
    }

    @Test
    @DisplayName("видалення організації чи користувача прибирає їхні підписки каскадом")
    void cascades() {
        User alice = user("alice@ukma.edu.ua", UserStatus.ACTIVE);
        User bob = user("bob@ukma.edu.ua", UserStatus.ACTIVE);
        subscriptions.subscribe(orgId, alice.id());
        subscriptions.subscribe(otherOrgId, alice.id());
        subscriptions.subscribe(otherOrgId, bob.id());

        organizations.deleteById(orgId);
        jdbc.sql("DELETE FROM app_user WHERE id = ?").param(bob.id()).update();

        assertThat(rows()).isEqualTo(1);
        assertThat(subscriptions.exists(otherOrgId, alice.id())).isTrue();
    }

    @Test
    @DisplayName("підписка на неіснуючу організацію відхиляється зовнішнім ключем")
    void unknownOrganizationIsRejected() {
        User alice = user("alice@ukma.edu.ua", UserStatus.ACTIVE);

        assertThatThrownBy(() -> subscriptions.subscribe(UUID.randomUUID(), alice.id()))
                .isInstanceOf(DataIntegrityViolationException.class);
    }
}
