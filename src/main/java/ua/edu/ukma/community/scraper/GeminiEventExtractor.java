package ua.edu.ukma.community.scraper;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.MediaType;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import ua.edu.ukma.community.common.LogSafe;
import ua.edu.ukma.community.config.ClockConfig;

import java.time.Duration;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;

/**
 * Розпізнає анонс у підписі до поста через Gemini API (FR-024). Модель отримує лише текст поста й час
 * публікації, без інструментів і доступу до мережі, і відповідає JSON за жорсткою схемою. Далі все
 * перевіряється тут: без назви чи часу, або якщо подія давно минула, — події немає.
 *
 * <p>Збої самого API ({@link ScraperException}) зупиняють збір з джерела, а відповідь, яку не вдалося
 * розібрати, лише пропускає цей пост: решта постів обробляється далі.
 */
public class GeminiEventExtractor implements EventExtractor {

    private static final Logger LOG = LoggerFactory.getLogger(GeminiEventExtractor.class);
    static final String BASE_URL = "https://generativelanguage.googleapis.com/v1beta";
    /** Пост «вчора відбулося…» — звіт, а не анонс; невеликий запас — на подію в день публікації. */
    static final Duration PAST_TOLERANCE = Duration.ofHours(12);
    private static final ObjectMapper JSON = new ObjectMapper();
    private static final DateTimeFormatter PUBLISHED =
            DateTimeFormatter.ofPattern("EEEE, d MMMM uuuu, HH:mm", Locale.ENGLISH);

    /** Схема відповіді (підмножина OpenAPI, яку приймає Gemini). */
    private static final Map<String, Object> RESPONSE_SCHEMA = Map.of(
            "type", "OBJECT",
            "properties", Map.of(
                    "isEvent", Map.of("type", "BOOLEAN"),
                    "title", Map.of("type", "STRING", "nullable", true),
                    "startsAt", Map.of("type", "STRING", "nullable", true,
                            "description", "ISO 8601 date-time with offset, Europe/Kyiv"),
                    "location", Map.of("type", "STRING", "nullable", true),
                    "description", Map.of("type", "STRING", "nullable", true)),
            "required", List.of("isEvent", "title", "startsAt", "location", "description"));

    private static final String INSTRUCTIONS = """
            You read Instagram posts of student organizations of NaUKMA university in Kyiv, Ukraine.
            Decide whether the post announces an upcoming event that people can attend: a meeting, lecture,
            workshop, party, tournament, trip and so on. Recaps of past events, giveaways, recruitment
            and general news are not events.

            If it is an event, fill in:
            - title: a short event name in the language of the post, without emoji or hashtags;
            - startsAt: start date and time in Kyiv time as ISO 8601 with offset,
              for example 2026-10-24T18:30:00+03:00. Resolve relative dates such as "this Saturday"
              or "завтра" from the publication time below. If the year is missing, take the nearest
              such date after the publication. If the date or the time is not stated, use null;
            - location: the place exactly as written in the post, or null;
            - description: one or two sentences about the event in the language of the post, or null.
            Never invent details that are not in the post. If it is not an event, set isEvent to false
            and everything else to null.
            """;

    private final RestClient client;
    private final String model;

    /**
     * @param builder білдер з таймаутами (див. {@link ScraperConfig}); у тестах — з моком сервера
     * @param apiKey  ключ Gemini API з Google AI Studio
     * @param model   назва моделі, напр. {@code gemini-3.8-flash}
     */
    public GeminiEventExtractor(RestClient.Builder builder, String apiKey, String model) {
        this.client = builder
                .baseUrl(BASE_URL)
                .defaultHeader("x-goog-api-key", apiKey)
                .build();
        this.model = model;
    }

    @Override
    public Optional<ExtractedEvent> extract(InstagramPost post) {
        if (post.caption().isBlank()) {
            return Optional.empty();
        }
        JsonNode response = call(prompt(post));
        String answer = response == null ? "" : response.path("candidates").path(0)
                .path("content").path("parts").path(0).path("text").asText("");
        if (answer.isBlank()) {
            // модель нічого не повернула (напр., спрацював фільтр безпеки): вважаємо, що події немає
            LOG.info("Gemini returned no answer for post {}", LogSafe.of(post.id()));
            return Optional.empty();
        }
        return parse(answer, post);
    }

    static String prompt(InstagramPost post) {
        String published = post.publishedAt().atZoneSameInstant(ClockConfig.KYIV).format(PUBLISHED);
        return INSTRUCTIONS + "\nPublished: " + published + " (Europe/Kyiv)\n<post>\n" + post.caption()
                + "\n</post>\n";
    }

    private JsonNode call(String prompt) {
        Map<String, Object> request = Map.of(
                "contents", List.of(Map.of("role", "user", "parts", List.of(Map.of("text", prompt)))),
                "generationConfig", Map.of(
                        "temperature", 0,
                        "responseMimeType", "application/json",
                        "responseSchema", RESPONSE_SCHEMA));
        try {
            return client.post()
                    .uri("/models/{model}:generateContent", model)
                    .contentType(MediaType.APPLICATION_JSON)
                    .body(request)
                    .retrieve()
                    .body(JsonNode.class);
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new ScraperException("Gemini: вичерпано ліміт запитів, решту постів оброблено буде пізніше", true);
        } catch (HttpClientErrorException e) {
            throw new ScraperException("Gemini відхилив запит (HTTP " + e.getStatusCode().value()
                    + "): перевірте ключ і назву моделі", false);
        } catch (RestClientException e) {
            LOG.warn("Gemini API is unavailable: {}", e.getClass().getSimpleName());
            throw new ScraperException("Gemini тимчасово недоступний", true);
        }
    }

    private static Optional<ExtractedEvent> parse(String answer, InstagramPost post) {
        JsonNode event;
        try {
            event = JSON.readTree(answer);
        } catch (JsonProcessingException e) {
            LOG.warn("Gemini answer for post {} is not JSON, skipping the post", LogSafe.of(post.id()));
            return Optional.empty();
        }
        if (!event.path("isEvent").asBoolean(false)) {
            return Optional.empty();
        }
        String title = text(event, "title");
        String startsAtText = text(event, "startsAt");
        if (title == null || startsAtText == null) {
            return Optional.empty();
        }
        OffsetDateTime startsAt;
        try {
            startsAt = parseStart(startsAtText);
        } catch (DateTimeParseException e) {
            LOG.info("Gemini gave an unreadable start {} for post {}", LogSafe.of(startsAtText),
                    LogSafe.of(post.id()));
            return Optional.empty();
        }
        if (startsAt.isBefore(post.publishedAt().minus(PAST_TOLERANCE))) {
            return Optional.empty();
        }
        return Optional.of(new ExtractedEvent(title, startsAt, text(event, "location"), text(event, "description")));
    }

    /** ISO 8601 зі зсувом; якщо модель забула зсув — вважаємо, що це київський час. */
    static OffsetDateTime parseStart(String value) {
        try {
            return OffsetDateTime.parse(value);
        } catch (DateTimeParseException e) {
            return LocalDateTime.parse(value).atZone(ClockConfig.KYIV).toOffsetDateTime();
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.path(field);
        if (!value.isTextual() || value.asText().isBlank()) {
            return null;
        }
        return value.asText().strip();
    }
}
