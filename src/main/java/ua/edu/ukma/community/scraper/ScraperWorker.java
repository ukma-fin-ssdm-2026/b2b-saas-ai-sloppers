package ua.edu.ukma.community.scraper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import ua.edu.ukma.community.common.LogSafe;
import ua.edu.ukma.community.event.EventService;
import ua.edu.ukma.community.event.ScrapedEvent;

import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;

/**
 * Один запуск збору (FR-023): для кожного увімкненого джерела бере останні пости, віддає нові моделі
 * й передає знайдені події в {@link EventService#ingest}. Там уже відсіюються дублікати (FR-025, FR-026)
 * і вирішується, публікувати одразу чи на модерацію (FR-030, FR-031).
 *
 * <p>Джерела ізольовані (NFR-007): тимчасовий збій Instagram повторюється до {@value #ATTEMPTS} разів,
 * а збій одного джерела записується лише йому (FR-028) і не зупиняє інші.
 *
 * <p>Які пости нові: опубліковані після попереднього успішного запуску (із запасом {@link #OVERLAP}).
 * Після збою чи на першому запуску — за останні {@link #LOOKBACK}; уже створені події відсіє
 * {@code ingest} за id поста, тож повторна обробка безпечна, лише коштує зайвих запитів до моделі.
 */
public class ScraperWorker {

    private static final Logger LOG = LoggerFactory.getLogger(ScraperWorker.class);
    static final int ATTEMPTS = 3;
    static final Duration OVERLAP = Duration.ofMinutes(30);
    static final Duration LOOKBACK = Duration.ofDays(14);

    private final SourceService sources;
    private final EventService events;
    private final PostFetcher fetcher;
    private final EventExtractor extractor;
    private final Clock clock;
    private final Duration retryPause;

    /**
     * @param retryPause пауза між повторами запиту до Instagram; у тестах — нуль
     */
    public ScraperWorker(SourceService sources, EventService events, PostFetcher fetcher,
                         EventExtractor extractor, Clock clock, Duration retryPause) {
        this.sources = sources;
        this.events = events;
        this.fetcher = fetcher;
        this.extractor = extractor;
        this.clock = clock;
        this.retryPause = retryPause;
    }

    /** @return скільки нових подій створено за запуск */
    public int collectAll() {
        int created = 0;
        for (ScraperSource source : sources.sourcesToCollect()) {
            try {
                created += collect(source);
            } catch (RuntimeException e) {
                // навіть якщо не вдалося записати статус (напр., БД на мить недоступна), інші джерела йдуть далі
                LOG.error("Scraper could not finish source {}", source.id(), e);
            }
        }
        return created;
    }

    int collect(ScraperSource source) {
        OffsetDateTime startedAt = OffsetDateTime.now(clock);
        int created = 0;
        try {
            OffsetDateTime since = newerThan(source, startedAt);
            for (InstagramPost post : fetchWithRetries(source.handle())) {
                if (!post.publishedAt().isBefore(since) && ingest(source, post)) {
                    created++;
                }
            }
        } catch (ScraperException e) {
            LOG.warn("Scraper source {} failed: {}", source.id(), LogSafe.of(e.getMessage()));
            sources.recordRun(source.id(), RunStatus.FAILED, e.getMessage());
            return created;
        } catch (RuntimeException e) {
            // голові — без деталей: у тексті винятку можуть бути SQL чи внутрішні імена
            LOG.error("Scraper source {} failed unexpectedly", source.id(), e);
            sources.recordRun(source.id(), RunStatus.FAILED, "Внутрішня помилка під час збору");
            return created;
        }
        sources.recordRun(source.id(), RunStatus.SUCCESS, null);
        if (created > 0) {
            LOG.info("Scraper source {}: {} new event(s)", source.id(), created);
        }
        return created;
    }

    private static OffsetDateTime newerThan(ScraperSource source, OffsetDateTime now) {
        if (source.lastRunStatus() == RunStatus.SUCCESS && source.lastRunAt() != null) {
            return source.lastRunAt().minus(OVERLAP);
        }
        return now.minus(LOOKBACK);
    }

    private List<InstagramPost> fetchWithRetries(String handle) {
        for (int attempt = 1; ; attempt++) {
            try {
                return fetcher.recentPosts(handle);
            } catch (ScraperException e) {
                if (!e.retryable() || attempt == ATTEMPTS) {
                    throw e;
                }
                LOG.info("Instagram attempt {} of {} for {} failed, retrying", attempt, ATTEMPTS, LogSafe.of(handle));
                pause();
            }
        }
    }

    private void pause() {
        try {
            Thread.sleep(retryPause.toMillis());
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new ScraperException("Збір перервано", false);
        }
    }

    /** @return {@code true}, якщо з поста з'явилася нова подія */
    private boolean ingest(ScraperSource source, InstagramPost post) {
        Optional<ExtractedEvent> found = extractor.extract(post);
        if (found.isEmpty()) {
            return false;
        }
        ExtractedEvent event = found.get();
        try {
            return events.ingest(new ScrapedEvent(source.organizationId(), source.id(), post.id(), event.title(),
                    event.startsAt(), post.permalink(), event.location(), event.description())).isPresent();
        } catch (IllegalArgumentException e) {
            // напр., назва з 2 символів чи надто довгий id: пропускаємо пост, а не все джерело
            LOG.info("Skipping post {} of source {}: {}", LogSafe.of(post.id()), source.id(),
                    LogSafe.of(e.getMessage()));
            return false;
        }
    }
}
