package ua.edu.ukma.community.scraper;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.client.SimpleClientHttpRequestFactory;
import org.springframework.web.client.RestClient;
import ua.edu.ukma.community.common.LogSafe;
import ua.edu.ukma.community.event.EventService;

import java.time.Clock;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

/**
 * Збирає скрейпер, якщо задано всі ключі: {@code INSTAGRAM_USER_ID}, {@code INSTAGRAM_ACCESS_TOKEN},
 * {@code GEMINI_API_KEY}. Інакше WARN у лог, і збір просто не запускається; решта сервісу працює,
 * а голови можуть підключати джерела наперед.
 */
@Configuration
public class ScraperConfig {

    private static final Logger LOG = LoggerFactory.getLogger(ScraperConfig.class);
    private static final Duration CONNECT_TIMEOUT = Duration.ofSeconds(5);
    private static final Duration INSTAGRAM_READ_TIMEOUT = Duration.ofSeconds(30);
    /** Модель відповідає довше за звичайний API. */
    private static final Duration GEMINI_READ_TIMEOUT = Duration.ofSeconds(60);
    private static final Duration RETRY_PAUSE = Duration.ofSeconds(5);

    @Bean
    ScraperScheduler scraperScheduler(@Value("${scraper.instagram.user-id:}") String igUserId,
                                      @Value("${scraper.instagram.access-token:}") String igToken,
                                      @Value("${scraper.instagram.api-version:v26.0}") String igApiVersion,
                                      @Value("${scraper.gemini.api-key:}") String geminiKey,
                                      @Value("${scraper.gemini.model:gemini-3.8-flash}") String geminiModel,
                                      SourceService sources, EventService events, Clock clock) {
        List<String> missing = new ArrayList<>();
        if (igUserId.isBlank()) {
            missing.add("INSTAGRAM_USER_ID");
        }
        if (igToken.isBlank()) {
            missing.add("INSTAGRAM_ACCESS_TOKEN");
        }
        if (geminiKey.isBlank()) {
            missing.add("GEMINI_API_KEY");
        }
        if (!missing.isEmpty()) {
            LOG.warn("Scraper is not configured ({} not set); Instagram sources will not be collected", missing);
            return new ScraperScheduler(Optional.empty());
        }
        PostFetcher fetcher = new InstagramGraphPostFetcher(builder(INSTAGRAM_READ_TIMEOUT), igApiVersion,
                igUserId, igToken);
        EventExtractor extractor = new GeminiEventExtractor(builder(GEMINI_READ_TIMEOUT), geminiKey, geminiModel);
        LOG.info("Scraper is configured: Instagram Graph API {}, Gemini model {}", LogSafe.of(igApiVersion),
                LogSafe.of(geminiModel));
        return new ScraperScheduler(Optional.of(
                new ScraperWorker(sources, events, fetcher, extractor, clock, RETRY_PAUSE)));
    }

    private static RestClient.Builder builder(Duration readTimeout) {
        SimpleClientHttpRequestFactory requestFactory = new SimpleClientHttpRequestFactory();
        requestFactory.setConnectTimeout(CONNECT_TIMEOUT);
        requestFactory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(requestFactory);
    }
}
