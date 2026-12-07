package ua.edu.ukma.community.storage;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Повторні спроби видалити файли, які не вдалося прибрати з першого разу (R7). */
@Component
public class StorageCleanupScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(StorageCleanupScheduler.class);

    private final ImageService images;

    public StorageCleanupScheduler(ImageService images) {
        this.images = images;
    }

    @Scheduled(initialDelayString = "${storage.cleanup.retry-initial-delay:PT2M}",
            fixedDelayString = "${storage.cleanup.retry-interval:PT5M}")
    public void retryDue() {
        int done = images.retryCleanup();
        if (done > 0) {
            LOG.info("Deleted {} leftover file(s) or folder(s) on retry", done);
        }
    }
}
