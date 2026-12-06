package ua.edu.ukma.community.storage;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import ua.edu.ukma.community.support.MutableClock;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;

/** R7: файл, який не вдалося видалити, не лишається в публічному бакеті назавжди. */
@DisplayName("ImageService: повторне видалення файлів (R7)")
class StorageCleanupTest {

    private static final String URL = "https://project.supabase.co/storage/v1/object/public/images/x/logo.png";
    private static final String FOLDER = "organizations/42";

    private MutableClock clock;
    private InMemoryStorageCleanupRepository queue;
    private FlakyStorage storage;
    private ImageService images;

    /** Сховище, що відмовляє цілі задану кількість разів (або кидає виняток), а потім видаляє. */
    static class FlakyStorage implements ImageStorage {
        final Map<String, Integer> failuresLeft = new HashMap<>();
        final List<String> deleted = new ArrayList<>();
        boolean throwInstead;

        @Override
        public String upload(String key, byte[] data, String contentType) {
            throw new UnsupportedOperationException();
        }

        @Override
        public boolean deleteQuietly(String publicUrl) {
            return delete(publicUrl);
        }

        @Override
        public boolean deleteFolderQuietly(String folder) {
            return delete(folder);
        }

        private boolean delete(String target) {
            int left = failuresLeft.getOrDefault(target, 0);
            if (left > 0) {
                failuresLeft.put(target, left - 1);
                if (throwInstead) {
                    throw new IllegalStateException("Supabase is down");
                }
                return false;
            }
            deleted.add(target);
            return true;
        }
    }

    @BeforeEach
    void setUp() {
        clock = MutableClock.startingAtFixtureNow();
        queue = new InMemoryStorageCleanupRepository();
        storage = new FlakyStorage();
        images = new ImageService(storage, queue, clock);
    }

    @Test
    @DisplayName("видалилося з першого разу — у черзі нічого; null — нічого не робить")
    void successfulDeleteLeavesNothingQueued() {
        images.deleteQuietly(URL);
        images.deleteQuietly(null);

        assertThat(storage.deleted).containsExactly(URL);
        assertThat(queue.find(CleanupTask.Kind.FILE, URL)).isEmpty();
    }

    @Test
    @DisplayName("не вийшло — у черзі; повтор через хвилину вдався — задача зникає")
    void failedDeleteIsRetried() {
        storage.failuresLeft.put(URL, 1);

        images.deleteQuietly(URL);

        assertThat(queue.find(CleanupTask.Kind.FILE, URL)).isPresent();
        assertThat(images.retryCleanup()).as("ще зарано").isZero();

        clock.advance(Duration.ofMinutes(1));
        assertThat(images.retryCleanup()).isEqualTo(1);
        assertThat(storage.deleted).containsExactly(URL);
        assertThat(queue.find(CleanupTask.Kind.FILE, URL)).isEmpty();
    }

    @Test
    @DisplayName("сховище кидає виняток — видалення все одно «тихе», папка стає в чергу")
    void exceptionsAreQuietAndQueued() {
        storage.throwInstead = true;
        storage.failuresLeft.put(FOLDER, 1);

        assertThatNoException().isThrownBy(() -> images.deleteFolderQuietly(FOLDER));

        assertThat(queue.find(CleanupTask.Kind.FOLDER, FOLDER)).isPresent();
        clock.advance(Duration.ofMinutes(1));
        images.retryCleanup();
        assertThat(storage.deleted).containsExactly(FOLDER);
    }

    @Test
    @DisplayName("паузи 1 хв, 10 хв, 1 год, 6 год, 24 год; після п'яти повторних спроб — FAILED, більше не пробує")
    void givesUpAfterMaxAttempts() {
        storage.failuresLeft.put(URL, Integer.MAX_VALUE);
        images.deleteQuietly(URL);

        // перша спроба — сам deleteQuietly; далі черга: повторні спроби з паузами CLEANUP_BACKOFF
        for (Duration pause : ImageService.CLEANUP_BACKOFF) {
            CleanupTask waiting = queue.find(CleanupTask.Kind.FILE, URL).orElseThrow();
            assertThat(waiting.nextAttemptAt()).isEqualTo(OffsetDateTime.now(clock).plus(pause));
            clock.advance(pause);
            images.retryCleanup();
        }

        CleanupTask failed = queue.find(CleanupTask.Kind.FILE, URL).orElseThrow();
        assertThat(failed.status()).isEqualTo(CleanupTask.Status.FAILED);
        assertThat(failed.attempts()).isEqualTo(ImageService.MAX_CLEANUP_ATTEMPTS);

        clock.advance(Duration.ofDays(7));
        images.retryCleanup();
        assertThat(queue.find(CleanupTask.Kind.FILE, URL).orElseThrow().attempts())
                .isEqualTo(ImageService.MAX_CLEANUP_ATTEMPTS);
    }

    @Test
    @DisplayName("та сама ціль удруге в черзі не дублюється")
    void sameTargetQueuedOnce() {
        storage.failuresLeft.put(URL, 2);

        images.deleteQuietly(URL);
        images.deleteQuietly(URL);

        clock.advance(Duration.ofMinutes(1));
        assertThat(queue.claimDue(OffsetDateTime.now(clock), OffsetDateTime.now(clock), 10)).hasSize(1);
    }
}
