package ua.edu.ukma.community.subscription;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** Повторні спроби листів, які не пішли з першого разу (R6). */
@Component
public class AnnouncementScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(AnnouncementScheduler.class);

    private final AnnouncementService announcements;

    public AnnouncementScheduler(AnnouncementService announcements) {
        this.announcements = announcements;
    }

    @Scheduled(initialDelayString = "${subscription.announcements.retry-initial-delay:PT1M}",
            fixedDelayString = "${subscription.announcements.retry-interval:PT1M}")
    public void retryDue() {
        // виняток (напр., база недоступна) Spring запише в лог, а наступний запуск спробує ще раз
        int sent = announcements.deliverDue();
        if (sent > 0) {
            LOG.info("Delivered {} announcement(s) on retry", sent);
        }
    }
}
