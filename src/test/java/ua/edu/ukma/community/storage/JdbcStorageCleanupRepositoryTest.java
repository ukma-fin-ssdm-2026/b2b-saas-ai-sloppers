package ua.edu.ukma.community.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import ua.edu.ukma.community.support.MutableClock;
import ua.edu.ukma.community.support.TestDatabase;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

/** Черга повторних видалень (R7) на справжньому PostgreSQL з міграцією V13. */
@Tag("integration")
@DisplayName("JdbcStorageCleanupRepository на PostgreSQL")
class JdbcStorageCleanupRepositoryTest {

    private static final String URL = "https://project.supabase.co/storage/v1/object/public/images/x/logo.png";

    private MutableClock clock;
    private JdbcStorageCleanupRepository queue;

    @BeforeEach
    void setUp() {
        TestDatabase.truncateAll();
        clock = MutableClock.startingAtFixtureNow();
        queue = new JdbcStorageCleanupRepository(JdbcClient.create(TestDatabase.dataSource()), clock);
    }

    private OffsetDateTime now() {
        return OffsetDateTime.now(clock);
    }

    @Test
    @DisplayName("постановка ідемпотентна; той самий шлях як файл і як папка — різні задачі")
    void enqueue() {
        queue.enqueue(CleanupTask.Kind.FILE, URL, now(), now());
        queue.enqueue(CleanupTask.Kind.FILE, URL, now(), now());
        queue.enqueue(CleanupTask.Kind.FOLDER, URL, now(), now());

        CleanupTask task = queue.find(CleanupTask.Kind.FILE, URL).orElseThrow();
        assertThat(task.status()).isEqualTo(CleanupTask.Status.PENDING);
        assertThat(task.attempts()).isZero();
        assertThat(task.nextAttemptAt()).isEqualTo(now());
        assertThat(queue.claimDue(now(), now().plusMinutes(15), 10)).hasSize(2);
    }

    @Test
    @DisplayName("claimDue: спроба рахується, задача відкладена; update і delete зберігаються")
    void claimUpdateDelete() {
        queue.enqueue(CleanupTask.Kind.FILE, URL, now(), now());

        List<CleanupTask> claimed = queue.claimDue(now(), now().plusMinutes(15), 10);

        assertThat(claimed).singleElement().satisfies(t -> assertThat(t.attempts()).isEqualTo(1));
        assertThat(queue.claimDue(now(), now().plusMinutes(15), 10)).isEmpty();

        queue.update(claimed.getFirst().retryAt(now().plusMinutes(10), "сховище мовчить", now()));
        clock.advance(Duration.ofMinutes(10));
        CleanupTask again = queue.claimDue(now(), now().plusMinutes(15), 10).getFirst();
        assertThat(again.attempts()).isEqualTo(2);
        assertThat(again.lastError()).isEqualTo("сховище мовчить");

        queue.delete(again.id());
        assertThat(queue.find(CleanupTask.Kind.FILE, URL)).isEmpty();
    }

    @Test
    @DisplayName("FAILED не забирається")
    void failedIsNotClaimed() {
        queue.enqueue(CleanupTask.Kind.FILE, URL, now(), now());
        CleanupTask claimed = queue.claimDue(now(), now(), 10).getFirst();
        queue.update(claimed.failed("здались", now()));

        clock.advance(Duration.ofDays(1));

        assertThat(queue.claimDue(now(), now(), 10)).isEmpty();
        assertThat(queue.find(CleanupTask.Kind.FILE, URL).orElseThrow().status())
                .isEqualTo(CleanupTask.Status.FAILED);
    }
}
