package ua.edu.ukma.community.scraper;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Що модель знайшла в пості (FR-024). Назва й час обов'язкові: без них подію не створюємо.
 *
 * @param location    місце проведення; {@code null}, якщо в пості його немає
 * @param description коротко, про що подія; {@code null}, якщо модель не дала
 */
public record ExtractedEvent(String title, OffsetDateTime startsAt, String location, String description) {

    public ExtractedEvent {
        Objects.requireNonNull(title, "title");
        Objects.requireNonNull(startsAt, "startsAt");
    }
}
