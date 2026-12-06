package ua.edu.ukma.community.organization;

import ua.edu.ukma.community.common.error.ApiException;

import java.text.Collator;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Теги організацій (FR-019): нормалізація, перевірка формату й порядок.
 *
 * <p>Тег зберігається в нижньому регістрі з одинарними пробілами, тож «  Дебати », «дебати» і «ДЕБАТИ»
 * — той самий тег і той самий рядок у словнику {@code tag} (див. data-model.md).
 */
final class OrganizationTags {

    static final int MAX_TAGS = 10;
    static final int MIN_LENGTH = 2;
    static final int MAX_LENGTH = 30;
    static final String FORMAT_MESSAGE = "Тег: 2–30 символів — літери й цифри, між словами пробіл, дефіс або апостроф";
    static final String TOO_MANY_MESSAGE = "Не більше " + MAX_TAGS + " тегів";

    /** За українською абеткою: «і», «ї», «є», «ґ» стоять на своїх місцях, а не після «я», як у Unicode. */
    static final Comparator<String> ORDER = ukrainianOrder();

    private static final Pattern WHITESPACE = Pattern.compile("\\s+");

    private OrganizationTags() {
    }

    /** Нижній регістр, пробіли по краях прибрано, всередині — по одному; різні апострофи зведено до {@code '}. */
    static String normalize(String raw) {
        if (raw == null) {
            return "";
        }
        return WHITESPACE.matcher(raw.strip()).replaceAll(" ")
                .toLowerCase(Locale.ROOT)
                .replace('’', '\'')
                .replace('ʼ', '\'');
    }

    /**
     * Теги з запиту на створення чи редагування.
     *
     * @return {@code null}, якщо поле не передано (теги не змінюються); інакше нормалізовані теги без дублікатів
     * @throws ApiException {@code VALIDATION_ERROR} з полем {@code tags}, якщо тег має неприпустимий формат
     *                      або тегів більше {@value #MAX_TAGS}
     */
    static List<String> fromRequest(List<String> raw) {
        if (raw == null) {
            return null;
        }
        Set<String> unique = new LinkedHashSet<>();
        for (String value : raw) {
            String tag = normalize(value);
            int length = tag.codePointCount(0, tag.length());
            if (length < MIN_LENGTH || length > MAX_LENGTH || !wellFormed(tag)) {
                throw ApiException.validation("tags", FORMAT_MESSAGE, value);
            }
            unique.add(tag);
        }
        if (unique.size() > MAX_TAGS) {
            throw ApiException.validation("tags", TOO_MANY_MESSAGE, unique.size());
        }
        return List.copyOf(unique);
    }

    /**
     * Літери й цифри, між словами — рівно один пробіл, дефіс або апостроф; на початку й у кінці роздільника
     * немає. Прохід по символах, а не регулярний вираз з вкладеними квантифікаторами (SpotBugs REDOS).
     */
    private static boolean wellFormed(String tag) {
        boolean afterSeparator = true; // тег не може починатися з роздільника
        for (int i = 0; i < tag.length(); ) {
            int codePoint = tag.codePointAt(i);
            boolean separator = codePoint == ' ' || codePoint == '\'' || codePoint == '-';
            if (separator ? afterSeparator : !Character.isLetterOrDigit(codePoint)) {
                return false;
            }
            afterSeparator = separator;
            i += Character.charCount(codePoint);
        }
        return !afterSeparator; // і не може закінчуватися ним
    }

    private static Comparator<String> ukrainianOrder() {
        Collator collator = Collator.getInstance(Locale.forLanguageTag("uk"));
        Comparator<String> alphabetical = collator::compare;
        // рівні для колатора рядки все одно впорядковуємо, інакше порядок залежав би від вхідного
        return alphabetical.thenComparing(Comparator.naturalOrder());
    }
}
