package ua.edu.ukma.community.scraper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.scheduling.annotation.Scheduled;

import java.util.Optional;

/**
 * Запускає збір за розкладом {@code scraper.cron} (FR-023), за київським часом. Без налаштованих ключів
 * Instagram і Gemini воркера немає, і запуск нічого не робить. Створюється в {@link ScraperConfig}.
 *
 * <p>Backend працює в одному поді (ADR-004 п.3), тож два збори одночасно не стартують.
 */
public class ScraperScheduler {

    private static final Logger LOG = LoggerFactory.getLogger(ScraperScheduler.class);

    private final Optional<ScraperWorker> worker;

    public ScraperScheduler(Optional<ScraperWorker> worker) {
        this.worker = worker;
    }

    @Scheduled(cron = "${scraper.cron:0 17 7 * * *}", zone = "Europe/Kyiv")
    public void run() {
        worker.ifPresent(w -> LOG.info("Scraper run finished: {} new event(s)", w.collectAll()));
    }
}
