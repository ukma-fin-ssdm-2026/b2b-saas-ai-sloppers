package ua.edu.ukma.community.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;
import ua.edu.ukma.community.common.LogSafe;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.error.FieldViolation;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.UUID;

/**
 * Перевіряє завантажений файл і кладе його в {@link ImageStorage}; видаляє файли так, щоб вони не лишалися
 * в публічному бакеті назавжди (R7): невдале видалення стає в чергу й повторюється у фоні
 * ({@link StorageCleanupScheduler}).
 */
@Service
public class ImageService {

    public static final long MAX_BYTES = 5L * 1024 * 1024;

    /** Скільки повторних спроб із черги (не рахуючи першої, у самому {@code deleteQuietly}). */
    static final int MAX_CLEANUP_ATTEMPTS = 5;
    /** Пауза перед повторною спробою: [0] — після першої невдалої, [N] — після N-ї повторної. */
    static final List<Duration> CLEANUP_BACKOFF = List.of(Duration.ofMinutes(1), Duration.ofMinutes(10),
            Duration.ofHours(1), Duration.ofHours(6), Duration.ofHours(24));
    static final Duration CLEANUP_LEASE = Duration.ofMinutes(15);
    private static final int CLEANUP_BATCH = 20;
    private static final int MAX_ERROR_LENGTH = 500;
    private static final int RANDOM_SUFFIX_LENGTH = 12;

    private static final Logger LOG = LoggerFactory.getLogger(ImageService.class);

    private final ImageStorage storage;
    private final StorageCleanupRepository cleanup;
    private final Clock clock;

    public ImageService(ImageStorage storage, StorageCleanupRepository cleanup, Clock clock) {
        this.storage = storage;
        this.cleanup = cleanup;
        this.clock = clock;
    }

    public String store(String folder, String name, MultipartFile file) {
        byte[] data = readValidated(file);
        ImageFormat format = ImageFormat.detect(data).orElseThrow(() -> new ApiException(
                ErrorCode.UNSUPPORTED_MEDIA_TYPE, "Підтримуються лише картинки JPEG, PNG і WebP",
                List.of(new FieldViolation("file", "Невідомий формат файлу", file.getOriginalFilename()))));
        String suffix = UUID.randomUUID().toString().replace("-", "").substring(0, RANDOM_SUFFIX_LENGTH);
        String key = folder + "/" + name + "-" + suffix + "." + format.extension();
        return storage.upload(key, data, format.contentType());
    }

    /** Видаляє файл; не вийшло — ставить у чергу на повтор (R7). Нічого не кидає. */
    public void deleteQuietly(String publicUrl) {
        if (publicUrl != null && !attempt(CleanupTask.Kind.FILE, publicUrl)) {
            schedule(CleanupTask.Kind.FILE, publicUrl);
        }
    }

    /** Видаляє папку; прибрано не все — ставить у чергу на повтор (R7). Нічого не кидає. */
    public void deleteFolderQuietly(String folder) {
        if (!attempt(CleanupTask.Kind.FOLDER, folder)) {
            schedule(CleanupTask.Kind.FOLDER, folder);
        }
    }

    /**
     * Повторює видалення, чий час настав. Вдалося — задача зникає; ні — наступна спроба через
     * {@link #CLEANUP_BACKOFF} (1 хв, 10 хв, 1 год, 6 год, 24 год); після {@value #MAX_CLEANUP_ATTEMPTS}
     * повторних спроб — {@code FAILED} і ERROR у лозі, файл треба прибрати вручну.
     *
     * @return скільки файлів чи папок прибрано
     */
    public int retryCleanup() {
        int done = 0;
        List<CleanupTask> batch;
        do {
            OffsetDateTime now = OffsetDateTime.now(clock);
            batch = cleanup.claimDue(now, now.plus(CLEANUP_LEASE), CLEANUP_BATCH);
            for (CleanupTask task : batch) {
                if (attempt(task.kind(), task.target())) {
                    cleanup.delete(task.id());
                    done++;
                } else {
                    reschedule(task);
                }
            }
        } while (batch.size() == CLEANUP_BATCH);
        return done;
    }

    private void reschedule(CleanupTask task) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        String error = "Сховище не підтвердило видалення";
        if (task.attempts() >= MAX_CLEANUP_ATTEMPTS) {
            cleanup.update(task.failed(error, now));
            LOG.error("Giving up deleting {} {} after {} attempts: remove it in Supabase Dashboard",
                    task.kind(), LogSafe.of(task.target()), task.attempts());
        } else {
            cleanup.update(task.retryAt(now.plus(CLEANUP_BACKOFF.get(task.attempts())), error, now));
        }
    }

    /** Одна спроба видалення; будь-який збій сховища — це просто «не вдалося», привід повторити. */
    private boolean attempt(CleanupTask.Kind kind, String target) {
        try {
            return kind == CleanupTask.Kind.FILE ? storage.deleteQuietly(target) : storage.deleteFolderQuietly(target);
        } catch (RuntimeException e) {
            LOG.warn("Deleting {} {} failed: {}", kind, LogSafe.of(target), LogSafe.of(truncate(e.getMessage())));
            return false;
        }
    }

    /** Навіть якщо черга недоступна (БД лежить), видалення «тихе»: файл лише лишиться в ERROR-лозі. */
    private void schedule(CleanupTask.Kind kind, String target) {
        try {
            // щойно спробували й не вийшло, тож наступна спроба — після першої паузи
            OffsetDateTime now = OffsetDateTime.now(clock);
            cleanup.enqueue(kind, target, now.plus(CLEANUP_BACKOFF.getFirst()), now);
        } catch (RuntimeException e) {
            LOG.error("Could not queue deletion of {} {}; it stays in the bucket: {}", kind, LogSafe.of(target),
                    LogSafe.of(truncate(e.getMessage())));
        }
    }

    private static String truncate(String message) {
        if (message == null || message.length() <= MAX_ERROR_LENGTH) {
            return message;
        }
        return message.substring(0, MAX_ERROR_LENGTH);
    }

    private static byte[] readValidated(MultipartFile file) {
        if (file == null || file.isEmpty()) {
            throw ApiException.validation("file", "Файл порожній", null);
        }
        if (file.getSize() > MAX_BYTES) {
            throw new ApiException(ErrorCode.PAYLOAD_TOO_LARGE, "Файл завеликий: не більше 5 МБ",
                    List.of(new FieldViolation("file", "Розмір " + file.getSize() + " байт",
                            file.getOriginalFilename())));
        }
        try {
            return file.getBytes();
        } catch (IOException e) {
            // клієнт обірвав завантаження чи тимчасовий файл зник: це не збій сервера (R11)
            throw new ApiException(ErrorCode.MALFORMED_REQUEST,
                    "Не вдалося прочитати файл: завантаження обірвалося. Спробуйте ще раз",
                    List.of(new FieldViolation("file", "Файл прочитано не повністю", file.getOriginalFilename())));
        }
    }
}
