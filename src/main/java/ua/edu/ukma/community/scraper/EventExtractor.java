package ua.edu.ukma.community.scraper;

import java.util.Optional;

/** Розпізнає анонс події в пості. Основна реалізація — {@link GeminiEventExtractor}. */
public interface EventExtractor {

    /**
     * @return подія, якщо пост анонсує майбутню подію і в ньому є назва та дата; інакше порожньо
     * @throws ScraperException якщо модель недоступна або відповіла не за схемою
     */
    Optional<ExtractedEvent> extract(InstagramPost post);
}
