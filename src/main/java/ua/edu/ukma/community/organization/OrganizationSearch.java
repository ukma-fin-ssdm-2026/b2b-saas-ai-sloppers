package ua.edu.ukma.community.organization;

import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Predicate;
import java.util.regex.Pattern;

/**
 * Пошук у каталозі організацій (FR-018, TC-010): за назвою, slug, описом і тегами, без урахування регістру
 * та закінчень слів.
 *
 * <p>Запит ділиться на слова, з кожного знімається типове українське закінчення («дебати» → «дебат»).
 * Організація підходить, якщо кожна така основа трапляється в її тексті, тож «дебати» знаходить
 * «Дебатний клуб», а «клуб програмування» — лише організацію, де є обидва слова.
 *
 * <p>Повнотекстовий пошук PostgreSQL тут не допоміг би: українського словника в стандартній поставці немає,
 * а {@code simple} не зводить словоформи. Каталог невеликий (A-002: до 30 організацій), тому пошук іде
 * в пам'яті — див. відкриту проблему R3 у {@code docs/reliability/reliability-report.md}.
 */
final class OrganizationSearch {

    /** Коротші основи не обрізаються: «клуб» не має стати «клу». */
    private static final int MIN_STEM = 4;
    private static final Pattern NON_WORD = Pattern.compile("[^\\p{L}\\p{N}]+");
    /** Від довших до коротших, щоб «ами» знімалося раніше за «и». */
    private static final List<String> ENDINGS = List.of(
                    "ями", "ами", "ові", "еві", "ого", "ому", "ими", "іми",
                    "ий", "ій", "ої", "ою", "ею", "ів", "їв", "ах", "ях", "ам", "ям", "ом", "ем", "им", "ім",
                    "а", "я", "о", "е", "и", "і", "ї", "у", "ю", "ь")
            .stream()
            .sorted(Comparator.comparingInt(String::length).reversed())
            .toList();

    private OrganizationSearch() {
    }

    /** Порожній або {@code null} запит підходить усім. */
    static Predicate<Organization> matching(String query) {
        List<String> stems = stems(query);
        if (stems.isEmpty()) {
            return organization -> true;
        }
        return organization -> {
            String text = searchableText(organization);
            return stems.stream().allMatch(text::contains);
        };
    }

    static List<String> stems(String query) {
        if (query == null) {
            return List.of();
        }
        return NON_WORD.splitAsStream(query.toLowerCase(Locale.ROOT))
                .filter(word -> !word.isEmpty())
                .map(OrganizationSearch::stem)
                .distinct()
                .toList();
    }

    static String stem(String word) {
        for (String ending : ENDINGS) {
            if (word.endsWith(ending) && word.length() - ending.length() >= MIN_STEM) {
                return word.substring(0, word.length() - ending.length());
            }
        }
        return word;
    }

    private static String searchableText(Organization organization) {
        StringBuilder text = new StringBuilder()
                .append(organization.name()).append(' ')
                .append(organization.slug()).append(' ');
        if (organization.description() != null) {
            text.append(organization.description()).append(' ');
        }
        text.append(String.join(" ", organization.tags()));
        return text.toString().toLowerCase(Locale.ROOT);
    }
}
