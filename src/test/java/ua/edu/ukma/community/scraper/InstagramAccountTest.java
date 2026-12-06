package ua.edu.ukma.community.scraper;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@DisplayName("InstagramAccount: що може вставити голова (FR-021)")
class InstagramAccountTest {

    @ParameterizedTest(name = "«{0}» → {1}")
    @CsvSource({
            "ukma.debate, ukma.debate",
            "@ukma.debate, ukma.debate",
            "'  UKMA.Debate  ', ukma.debate",
            "https://www.instagram.com/ukma.debate/, ukma.debate",
            "https://instagram.com/ukma.debate, ukma.debate",
            "http://m.instagram.com/ukma_debate/, ukma_debate",
            "instagram.com/ukma.debate, ukma.debate",
            "https://www.instagram.com/ukma.debate?igsh=MWQ1ZGUxMzBkMA==, ukma.debate",
            "https://www.instagram.com/ukma.debate/#top, ukma.debate"
    })
    void acceptsUsernamesAndProfileLinks(String raw, String username) {
        InstagramAccount account = InstagramAccount.parse(raw);

        assertThat(account.username()).isEqualTo(username);
        assertThat(account.profileUrl()).isEqualTo("https://www.instagram.com/" + username + "/");
    }

    @ParameterizedTest(name = "«{0}» відхиляється")
    @NullAndEmptySource
    @ValueSource(strings = {
            "   ",
            // TC-018: інші типи джерел (FR-067)
            "https://t.me/ukma_debate", "https://www.facebook.com/ukma.debate", "facebook.com",
            // посилання на допис чи розділ, а не на профіль
            "https://www.instagram.com/p/C1a2b3c4d5/", "https://www.instagram.com/reel/C1a2b3/",
            "https://www.instagram.com/explore/", "https://www.instagram.com/",
            // не username за правилами Instagram
            "ukma debate", "ukma..debate", "ukma.debate.", "дебатний_клуб", "a234567890123456789012345678901"
    })
    void rejectsWithExplanation(String raw) {
        assertThatThrownBy(() -> InstagramAccount.parse(raw))
                .isInstanceOfSatisfying(ApiException.class, e -> {
                    assertThat(e.code()).isEqualTo(ErrorCode.VALIDATION_ERROR);
                    assertThat(e.details()).singleElement().satisfies(v -> {
                        assertThat(v.field()).isEqualTo("account");
                        assertThat(v.message()).isNotBlank();
                    });
                });
    }

    @ParameterizedTest(name = "канонічне посилання {0} читається назад")
    @ValueSource(strings = {"ukma.debate", "ukma_debate", "a"})
    void profileUrlRoundTrips(String username) {
        String url = new InstagramAccount(username).profileUrl();

        assertThat(InstagramAccount.fromProfileUrl(url).username()).isEqualTo(username);
    }
}
