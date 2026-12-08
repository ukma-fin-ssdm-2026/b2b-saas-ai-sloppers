package ua.edu.ukma.community.scraper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ua.edu.ukma.community.common.LogSafe;

import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.List;

/**
 * Пости через офіційний Instagram Graph API, ендпоінт Business Discovery. Один професійний акаунт
 * платформи ({@code igUserId} + його токен) читає публічні пости інших професійних акаунтів (Business
 * або Creator). Організаціям нічого не треба налаштовувати, лише вказати посилання на свій профіль.
 * Особистий акаунт API не віддає: голова побачить це як помилку джерела (FR-028).
 *
 * <p>Токен іде в заголовку, а не в URL, щоб не потрапити в повідомлення винятків і логи.
 */
public class InstagramGraphPostFetcher implements PostFetcher {

    private static final Logger LOG = LoggerFactory.getLogger(InstagramGraphPostFetcher.class);
    private static final ObjectMapper JSON = new ObjectMapper();
    static final String BASE_URL = "https://graph.facebook.com";
    /** Скільки останніх постів беремо за запуск: за добу між запусками цього з запасом вистачає. */
    static final int MEDIA_LIMIT = 20;
    /** Graph API пише зсув без двокрапки: {@code 2026-10-21T10:00:00+0000}. */
    private static final DateTimeFormatter TIMESTAMP = DateTimeFormatter.ofPattern("uuuu-MM-dd'T'HH:mm:ssxx");
    private static final String NOT_PROFESSIONAL_HINT =
            "Перевірте, що акаунт публічний і професійний (Business або Creator)";

    private final RestClient client;
    private final String apiVersion;
    private final String igUserId;

    /**
     * @param builder     білдер з таймаутами (див. {@link ScraperConfig}); у тестах — з моком сервера
     * @param apiVersion  версія Graph API, напр. {@code v26.0}
     * @param igUserId    Instagram user id професійного акаунта платформи
     * @param accessToken токен цього акаунта
     */
    public InstagramGraphPostFetcher(RestClient.Builder builder, String apiVersion, String igUserId,
                                     String accessToken) {
        this.client = builder
                .baseUrl(BASE_URL)
                .defaultHeader("Authorization", "Bearer " + accessToken)
                .build();
        this.apiVersion = apiVersion;
        this.igUserId = igUserId;
    }

    @Override
    public List<InstagramPost> recentPosts(String handle) {
        String fields = "business_discovery.username(" + handle + "){media.limit(" + MEDIA_LIMIT
                + "){id,caption,timestamp,permalink}}";
        JsonNode body;
        try {
            // змінні шаблону кодуються повністю, тож дужки й коми в fields не зламають URL
            body = client.get()
                    .uri(uri -> uri.path("/{version}/{igUserId}")
                            .queryParam("fields", "{fields}")
                            .build(apiVersion, igUserId, fields))
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException e) {
            throw new ScraperException("Instagram відхилив запит: " + errorMessage(e) + ". "
                    + NOT_PROFESSIONAL_HINT, false);
        } catch (RestClientException e) {
            // сам виняток не логуємо: у його тексті повний URL запиту
            LOG.warn("Instagram Graph API is unavailable for {}: {}", LogSafe.of(handle),
                    e.getClass().getSimpleName());
            throw new ScraperException("Instagram тимчасово недоступний", true);
        }
        return parse(body);
    }

    private static List<InstagramPost> parse(JsonNode body) {
        List<InstagramPost> posts = new ArrayList<>();
        if (body == null) {
            return posts;
        }
        for (JsonNode media : body.path("business_discovery").path("media").path("data")) {
            String id = media.path("id").asText("");
            String permalink = media.path("permalink").asText("");
            String timestamp = media.path("timestamp").asText("");
            if (id.isEmpty() || permalink.isEmpty() || timestamp.isEmpty()) {
                continue;
            }
            try {
                posts.add(new InstagramPost(id, media.path("caption").asText(""),
                        OffsetDateTime.parse(timestamp, TIMESTAMP), permalink));
            } catch (DateTimeParseException e) {
                LOG.warn("Skipping Instagram post {} with unexpected timestamp {}", LogSafe.of(id),
                        LogSafe.of(timestamp));
            }
        }
        return posts;
    }

    /** Текст помилки з тіла Graph API ({@code {"error":{"message":...}}}); без нього — лише HTTP-статус. */
    private static String errorMessage(HttpClientErrorException e) {
        try {
            String message = JSON.readTree(e.getResponseBodyAsString()).path("error").path("message").asText("");
            if (!message.isBlank()) {
                return message;
            }
        } catch (JsonProcessingException notJson) {
            // тіло не JSON: лишаємо статус
            LOG.debug("Instagram error body is not JSON");
        }
        return "HTTP " + e.getStatusCode().value();
    }
}
