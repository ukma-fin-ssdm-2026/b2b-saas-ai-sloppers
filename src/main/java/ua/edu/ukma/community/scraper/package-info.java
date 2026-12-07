/**
 * Scraper Worker (C-07).
 *
 * <p>Готово: джерела подій ({@link ua.edu.ukma.community.scraper.SourceService}) — голова підключає
 * Instagram-акаунт, вмикає чи вимикає його, бачить стан останнього запуску (FR-021, FR-022, FR-028).
 * Для збору сервіс уже дає {@code sourcesToCollect()} і {@code recordRun(...)}, а знайдену подію воркер
 * передає в {@code EventService.ingest(ScrapedEvent)}: там дедуплікація (FR-025) і модерація (FR-030).
 *
 * <p>Ще ні: сам збір постів за розкладом і розпізнавання подій у тексті (FR-023, FR-024, FR-026).
 */
package ua.edu.ukma.community.scraper;
