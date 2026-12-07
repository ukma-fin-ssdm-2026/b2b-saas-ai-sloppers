package ua.edu.ukma.community.common.error;

import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Перекладає порушення обмеження БД у відповідь API (R11).
 *
 * <p>Сервіси перевіряють унікальність заздалегідь, але ця перевірка надійна лише в межах одного процесу:
 * другий под, паралельний запит чи ручний запис у БД проходять повз неї, і тоді спрацьовує обмеження
 * PostgreSQL. Для відомих обмежень відповідь та сама, що й від перевірки в сервісі (наприклад,
 * {@code SLUG_ALREADY_EXISTS}), для решти — загальний {@code CONFLICT}.
 */
final class DatabaseConflicts {

    /**
     * PostgreSQL називає обмеження в повідомленні: {@code violates unique constraint "organization_slug_key"}.
     * Розбір розрахований на англійські повідомлення ({@code lc_messages} у Supabase, CNPG і контейнері
     * {@code postgres:17} для тестів); з іншою мовою сервера відповідь буде загальним {@code CONFLICT} — теж 409.
     */
    private static final Pattern CONSTRAINT = Pattern.compile("constraint \"([^\"]+)\"");
    private static final int MAX_CAUSE_DEPTH = 10;

    record Conflict(ErrorCode code, String message, List<FieldViolation> details) {
    }

    static final Conflict GENERIC = new Conflict(ErrorCode.CONFLICT,
            "Запит суперечить поточному стану даних: їх щойно змінили. Оновіть сторінку й спробуйте ще раз",
            List.of());

    private static final String ALREADY_COMPLAINED = "Ви вже скаржилися на цей контент";

    /** Обмеження з міграцій, для яких сервіс уже має власний код помилки. */
    private static final Map<String, Conflict> KNOWN = Map.of(
            "organization_slug_key", new Conflict(ErrorCode.SLUG_ALREADY_EXISTS,
                    "Організація з таким slug уже існує", List.of(new FieldViolation("slug", "Slug зайнятий", null))),
            "app_user_email_key", new Conflict(ErrorCode.EMAIL_ALREADY_REGISTERED,
                    "Акаунт з цією поштою вже існує. Увійдіть або запросіть код підтвердження повторно", List.of()),
            "advert_response_once", new Conflict(ErrorCode.ALREADY_REPLIED,
                    "Ви вже відгукнулися на це оголошення", List.of()),
            "author_rating_once", new Conflict(ErrorCode.ALREADY_RATED,
                    "Ви вже оцінили автора за це оголошення", List.of()),
            "complaint_once_advert_idx", new Conflict(ErrorCode.ALREADY_COMPLAINED, ALREADY_COMPLAINED, List.of()),
            "complaint_once_response_idx", new Conflict(ErrorCode.ALREADY_COMPLAINED, ALREADY_COMPLAINED, List.of()),
            "ban_one_active_idx", new Conflict(ErrorCode.ALREADY_BANNED, "Користувач уже заблокований", List.of()),
            "banned_word_word_key", new Conflict(ErrorCode.BANNED_WORD_EXISTS,
                    "Це слово вже у списку заборонених", List.of()),
            "scraper_source_url_key", new Conflict(ErrorCode.SOURCE_ALREADY_EXISTS,
                    "Цей Instagram-акаунт уже підключено як джерело",
                    List.of(new FieldViolation("account", "Акаунт уже підключено", null))));

    private DatabaseConflicts() {
    }

    /** Ім'я обмеження з ланцюжка причин; порожньо, якщо драйвер його не назвав (напр., NOT NULL). */
    static Optional<String> constraintName(Throwable error) {
        Throwable cause = error;
        // обмеження глибини — на випадок циклу в ланцюжку причин
        for (int depth = 0; cause != null && depth < MAX_CAUSE_DEPTH; depth++, cause = cause.getCause()) {
            String message = cause.getMessage();
            if (message != null) {
                Matcher matcher = CONSTRAINT.matcher(message);
                if (matcher.find()) {
                    return Optional.of(matcher.group(1));
                }
            }
        }
        return Optional.empty();
    }

    static Conflict of(String constraint) {
        return constraint == null ? GENERIC : KNOWN.getOrDefault(constraint, GENERIC);
    }
}
