package ua.edu.ukma.community.event;

import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Locale;
import java.util.regex.Pattern;

/**
 * Ключ для пошуку однієї й тієї самої події з різних джерел (FR-026): назва без регістру, емодзі й розділових
 * знаків плюс час початку, округлений до 15 хвилин. Час зводиться до UTC, тож однаковий момент
 * у різних зсувах (+02:00 зі скрейпера, UTC з бази) дає той самий ключ.
 */
public final class DedupKey {

    private static final int BUCKET_MINUTES = 15;

    private static final Pattern NOT_LETTER_OR_DIGIT = Pattern.compile("[^\\p{L}\\p{N}]+");

    private DedupKey() {
    }

    public static String of(String title, OffsetDateTime startsAt) {
        return normalizeTitle(title) + "|" + roundDown(startsAt);
    }

    private static OffsetDateTime roundDown(OffsetDateTime startsAt) {
        OffsetDateTime utc = startsAt.withOffsetSameInstant(ZoneOffset.UTC);
        int minute = utc.getMinute() / BUCKET_MINUTES * BUCKET_MINUTES;
        return utc.withMinute(minute).withSecond(0).withNano(0);
    }

    private static String normalizeTitle(String title) {
        return NOT_LETTER_OR_DIGIT.matcher(title.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }
}
