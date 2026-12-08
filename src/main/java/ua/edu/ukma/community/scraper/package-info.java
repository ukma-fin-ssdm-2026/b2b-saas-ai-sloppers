/**
 * Scraper Worker (C-07).
 *
 * <p>Джерела подій ({@link ua.edu.ukma.community.scraper.SourceService}): голова підключає Instagram-акаунт,
 * вмикає чи вимикає його, бачить стан останнього запуску (FR-021, FR-022, FR-028).
 *
 * <p>Збір ({@link ua.edu.ukma.community.scraper.ScraperWorker}) за розкладом {@code scraper.cron} (FR-023):
 * <ol>
 *   <li>{@link ua.edu.ukma.community.scraper.InstagramGraphPostFetcher} бере останні пости акаунта через
 *       Instagram Graph API (Business Discovery). Акаунт має бути публічним і професійним;</li>
 *   <li>{@link ua.edu.ukma.community.scraper.GeminiEventExtractor} розпізнає в підписі назву, час, місце
 *       й опис (FR-024);</li>
 *   <li>{@code EventService.ingest(ScrapedEvent)} відсіює дублікати (FR-025, FR-026) і публікує подію
 *       або ставить її на модерацію (FR-030, FR-031).</li>
 * </ol>
 * Без ключів ({@code INSTAGRAM_USER_ID}, {@code INSTAGRAM_ACCESS_TOKEN}, {@code GEMINI_API_KEY}) збір
 * вимкнено, див. {@link ua.edu.ukma.community.scraper.ScraperConfig}.
 */
package ua.edu.ukma.community.scraper;
