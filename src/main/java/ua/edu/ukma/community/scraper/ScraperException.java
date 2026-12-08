package ua.edu.ukma.community.scraper;

/**
 * Збій Instagram чи моделі під час збору. Повідомлення показується голові як помилка останнього запуску
 * (FR-028), тому в ньому немає токенів, URL запитів і стектрейсів.
 */
public class ScraperException extends RuntimeException {

    private static final long serialVersionUID = 1L;

    /** Тимчасовий збій (5xx, тайм-аут, вичерпана квота): є сенс повторити (NFR-007). */
    private final boolean retryable;

    public ScraperException(String message, boolean retryable) {
        super(message);
        this.retryable = retryable;
    }

    public boolean retryable() {
        return retryable;
    }
}
