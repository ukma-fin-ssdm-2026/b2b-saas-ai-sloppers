package ua.edu.ukma.community.scraper;

import ua.edu.ukma.community.common.error.ApiException;

import java.util.Locale;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Instagram-акаунт організації з того, що вставив голова: {@code ukma.debate}, {@code @ukma.debate}
 * або посилання на профіль, зокрема з {@code ?igsh=…} (FR-021). Голові досить скопіювати посилання —
 * більше нічого вводити не треба.
 *
 * @param handle ім'я акаунта у нижньому регістрі (Instagram не розрізняє регістр), без {@code @}
 */
public record InstagramAccount(String handle) {

    static final String FIELD = "account";
    private static final String PROFILE_BASE = "https://www.instagram.com/";

    /** Правила Instagram: латиниця, цифри, крапка, підкреслення, до 30 символів. */
    private static final Pattern USERNAME = Pattern.compile("[a-z0-9._]{1,30}");
    private static final Pattern PROFILE_URL = Pattern.compile(
            "(?:https?://)?(?:www\\.|m\\.)?instagram\\.com/([^/?#]+)/?(?:[?#].*)?", Pattern.CASE_INSENSITIVE);
    /** Перші сегменти шляху, що ведуть на допис чи службову сторінку, а не на профіль. */
    private static final Set<String> NOT_PROFILES =
            Set.of("p", "reel", "reels", "stories", "explore", "accounts", "tv", "direct");

    /**
     * @throws ApiException {@code VALIDATION_ERROR} з полем {@value #FIELD} і поясненням, що не так
     */
    public static InstagramAccount parse(String raw) {
        String value = raw == null ? "" : raw.strip();
        if (value.isEmpty()) {
            throw invalid("Вкажіть Instagram-акаунт організації: username або посилання на профіль", raw);
        }
        if (looksLikeLink(value)) {
            Matcher link = PROFILE_URL.matcher(value);
            if (!link.matches()) {
                throw invalid(value.toLowerCase(Locale.ROOT).contains("instagram.com")
                        ? "Посилання має вести на профіль, напр. " + PROFILE_BASE + "ukma.debate/"
                        : "Підтримується лише Instagram (FR-067)", raw);
            }
            value = link.group(1);
            if (NOT_PROFILES.contains(value.toLowerCase(Locale.ROOT))) {
                throw invalid("Це посилання на допис чи розділ Instagram, а не на акаунт організації", raw);
            }
        }
        String username = (value.startsWith("@") ? value.substring(1) : value).toLowerCase(Locale.ROOT);
        if (!USERNAME.matcher(username).matches() || username.contains("..") || username.endsWith(".")) {
            throw invalid("Невалідний username Instagram: латинські літери, цифри, крапка й підкреслення, "
                    + "до 30 символів", raw);
        }
        return new InstagramAccount(username);
    }

    /** Назад із канонічного посилання, яке зберігається в БД. */
    static InstagramAccount fromProfileUrl(String url) {
        return parse(url);
    }

    /** Канонічне посилання на профіль: одне на акаунт, тож за ним перевіряється унікальність. */
    public String profileUrl() {
        return PROFILE_BASE + handle + "/";
    }

    private static boolean looksLikeLink(String value) {
        return value.contains("/") || value.toLowerCase(Locale.ROOT).contains(".com");
    }

    private static ApiException invalid(String message, String raw) {
        return ApiException.validation(FIELD, message, raw);
    }
}
