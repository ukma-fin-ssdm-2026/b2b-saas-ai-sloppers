package ua.edu.ukma.community.scraper;

import java.time.OffsetDateTime;
import java.util.Objects;

/**
 * Пост Instagram у тому вигляді, який потрібен скрейперу.
 *
 * @param id          ідентифікатор медіа в Instagram; за ним відсіюються вже оброблені пости (FR-025)
 * @param caption     підпис до поста; порожній рядок, якщо підпису немає
 * @param publishedAt коли пост опубліковано; від цього моменту модель рахує «у суботу», «завтра» тощо
 * @param permalink   посилання на пост, зберігається в події (FR-027)
 */
public record InstagramPost(String id, String caption, OffsetDateTime publishedAt, String permalink) {

    public InstagramPost {
        Objects.requireNonNull(id, "id");
        Objects.requireNonNull(publishedAt, "publishedAt");
        Objects.requireNonNull(permalink, "permalink");
        caption = caption == null ? "" : caption;
    }
}
