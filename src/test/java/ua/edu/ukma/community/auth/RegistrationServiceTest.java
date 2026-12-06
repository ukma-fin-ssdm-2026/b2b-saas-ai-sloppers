package ua.edu.ukma.community.auth;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.support.MutableClock;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatNoException;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static ua.edu.ukma.community.auth.AuthTestSupport.ADMIN_EMAIL;
import static ua.edu.ukma.community.auth.AuthTestSupport.FAST_BCRYPT;
import static ua.edu.ukma.community.auth.AuthTestSupport.PROPERTIES;

@DisplayName("RegistrationService: реєстрація і підтвердження пошти (FR-001–FR-003, US-001)")
class RegistrationServiceTest {

    static final String EMAIL = "student@ukma.edu.ua";

    InMemoryUserRepository users;
    MutableClock clock;
    List<String> sentCodes;
    RegistrationService service;

    @BeforeEach
    void setUp() {
        users = new InMemoryUserRepository();
        clock = MutableClock.startingAtFixtureNow();
        sentCodes = new ArrayList<>();
        CodeSender sender = (email, code) -> sentCodes.add(code);
        service = new RegistrationService(users, FAST_BCRYPT, sender, PROPERTIES, clock);
    }

    private String lastCode() {
        return sentCodes.get(sentCodes.size() - 1);
    }

    private static ErrorCode codeOf(Throwable e) {
        return ((ApiException) e).code();
    }

    @Test
    @DisplayName("TC-001: пошта @ukma.edu.ua → неактивний акаунт, надіслано 6-значний код, пароль лише хешем")
    void registersPendingUserAndSendsCode() {
        User user = service.register("  Student@UKMA.edu.ua ", "password123");

        assertThat(user.email()).isEqualTo(EMAIL);
        assertThat(user.status()).isEqualTo(UserStatus.PENDING);
        assertThat(user.passwordHash()).isNotEqualTo("password123");
        assertThat(FAST_BCRYPT.matches("password123", user.passwordHash())).isTrue();
        assertThat(sentCodes).singleElement().asString().matches("\\d{6}");
        assertThat(user.verification().codeHash()).isNotEqualTo(lastCode());
        assertThat(user.toString()).doesNotContain(user.passwordHash());
    }

    @ParameterizedTest
    @ValueSource(strings = {"student@gmail.com", "student@ukma.edu.ua.evil.com", "student@sub.ukma.edu.ua",
            "a@b@ukma.edu.ua", "@ukma.edu.ua", "student@u\u212Ama.edu.ua"})
    @DisplayName("TC-002: інший домен → 400, акаунт не створено, лист не надіслано")
    void rejectsOtherDomains(String email) {
        assertThatThrownBy(() -> service.register(email, "password123"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VALIDATION_ERROR));
        assertThat(sentCodes).isEmpty();
    }

    @Test
    @DisplayName("повторна реєстрація тієї ж пошти (без урахування регістру) → 409")
    void duplicateEmailRejected() {
        service.register(EMAIL, "password123");

        assertThatThrownBy(() -> service.register("STUDENT@ukma.edu.ua", "other-password"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.EMAIL_ALREADY_REGISTERED));
    }

    @Test
    @DisplayName("пошта з AUTH_ADMIN_EMAILS отримує Global Admin, інші — ні")
    void adminEmailsBecomeGlobalAdmins() {
        assertThat(service.register(ADMIN_EMAIL, "password123").globalAdmin()).isTrue();
        assertThat(service.register(EMAIL, "password123").globalAdmin()).isFalse();
    }

    @Test
    @DisplayName("правильний код протягом 15 хв активує акаунт і прибирає код")
    void correctCodeActivates() {
        service.register(EMAIL, "password123");
        clock.advance(Duration.ofMinutes(14));

        service.verify(EMAIL, lastCode());

        User user = users.findByEmail(EMAIL).orElseThrow();
        assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.verification()).isNull();
    }

    @Test
    @DisplayName("TC-003: код після 15 хвилин недійсний; новий код активує акаунт")
    void expiredCodeThenNewCode() {
        service.register(EMAIL, "password123");
        String oldCode = lastCode();
        clock.advance(Duration.ofMinutes(15));

        assertThatThrownBy(() -> service.verify(EMAIL, oldCode))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_CODE_EXPIRED));

        service.resendCode(EMAIL);
        service.verify(EMAIL, lastCode());
        assertThat(users.findByEmail(EMAIL).orElseThrow().isActive()).isTrue();
    }

    @Test
    @DisplayName("TC-003: після 5 невдалих спроб навіть правильний код не приймається")
    void fiveFailedAttemptsInvalidateCode() {
        service.register(EMAIL, "password123");
        String code = lastCode();
        String wrong = code.equals("000000") ? "111111" : "000000";
        for (int i = 0; i < 5; i++) {
            assertThatThrownBy(() -> service.verify(EMAIL, wrong))
                    .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
        }

        assertThatThrownBy(() -> service.verify(EMAIL, code))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_CODE_EXPIRED));
    }

    @Test
    @DisplayName("новий код не частіше ніж раз на хвилину; старий код після цього недійсний")
    void resendCooldownAndOldCodeInvalid() {
        service.register(EMAIL, "password123");
        String first = lastCode();

        assertThatThrownBy(() -> service.resendCode(EMAIL))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.TOO_MANY_REQUESTS));

        clock.advance(Duration.ofSeconds(61));
        service.resendCode(EMAIL);
        String second = lastCode();

        if (!first.equals(second)) {
            assertThatThrownBy(() -> service.verify(EMAIL, first))
                    .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
        }
        service.verify(EMAIL, second);
        assertThat(users.findByEmail(EMAIL).orElseThrow().isActive()).isTrue();
    }

    @Test
    @DisplayName("resend для невідомої або вже підтвердженої пошти нічого не робить і не кидає помилку")
    void resendIsSilentForUnknownOrActive() {
        assertThatNoException().isThrownBy(() -> service.resendCode("nobody@ukma.edu.ua"));
        service.register(EMAIL, "password123");
        service.verify(EMAIL, lastCode());
        clock.advance(Duration.ofMinutes(5));

        service.resendCode(EMAIL);

        assertThat(sentCodes).hasSize(1);
    }

    @Test
    @DisplayName("лист не пішов → акаунт не створено, повторна реєстрація проходить без 409")
    void mailFailureDoesNotLeaveAccount() {
        CodeSender failingOnce = new CodeSender() {
            private boolean failed;

            @Override
            public void send(String email, String code) {
                if (!failed) {
                    failed = true;
                    throw new ApiException(ErrorCode.MAIL_UNAVAILABLE, "smtp down");
                }
                sentCodes.add(code);
            }
        };
        service = new RegistrationService(users, FAST_BCRYPT, failingOnce, PROPERTIES, clock);

        assertThatThrownBy(() -> service.register(EMAIL, "password123"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.MAIL_UNAVAILABLE));
        assertThat(users.findByEmail(EMAIL)).isEmpty();

        service.register(EMAIL, "password123");
        assertThat(users.findByEmail(EMAIL)).isPresent();
        assertThat(sentCodes).hasSize(1);
    }

    @Test
    @DisplayName("resend: лист не пішов → старий код діє, повторити можна одразу, без паузи")
    void resendMailFailureKeepsOldCode() {
        service.register(EMAIL, "password123");
        String oldCode = lastCode();
        clock.advance(Duration.ofSeconds(61));
        RegistrationService failing = new RegistrationService(users, FAST_BCRYPT, (email, code) -> {
            throw new ApiException(ErrorCode.MAIL_UNAVAILABLE, "smtp down");
        }, PROPERTIES, clock);

        assertThatThrownBy(() -> failing.resendCode(EMAIL))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.MAIL_UNAVAILABLE));

        service.resendCode(EMAIL);
        assertThat(sentCodes).hasSize(2);
        if (!oldCode.equals(lastCode())) {
            assertThatThrownBy(() -> service.verify(EMAIL, oldCode))
                    .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
        }
    }

    @Test
    @DisplayName("повторне підтвердження → 409, невідома пошта → як неправильний код")
    void verifyEdgeCases() {
        assertThatThrownBy(() -> service.verify("nobody@ukma.edu.ua", "123456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));

        service.register(EMAIL, "password123");
        service.verify(EMAIL, lastCode());
        assertThatThrownBy(() -> service.verify(EMAIL, lastCode()))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.ACCOUNT_ALREADY_VERIFIED));
    }

    // ---- скидання пароля (FR-065) ----

    private void registerAndVerify() {
        service.register(EMAIL, "password123");
        service.verify(EMAIL, lastCode());
    }

    private String passwordHash() {
        return users.findByEmail(EMAIL).orElseThrow().passwordHash();
    }

    @Test
    @DisplayName("FR-065: код із листа + новий пароль → старий пароль не підходить, код одноразовий")
    void resetsPasswordWithCode() {
        registerAndVerify();
        service.requestPasswordReset("  Student@UKMA.edu.ua ");
        String code = lastCode();

        service.resetPassword(EMAIL, code, "new-password-456");

        User user = users.findByEmail(EMAIL).orElseThrow();
        assertThat(FAST_BCRYPT.matches("new-password-456", user.passwordHash())).isTrue();
        assertThat(FAST_BCRYPT.matches("password123", user.passwordHash())).isFalse();
        assertThat(user.status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(user.verification()).isNull();
        assertThatThrownBy(() -> service.resetPassword(EMAIL, code, "third-password-789"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_CODE_EXPIRED));
    }

    @Test
    @DisplayName("FR-065: невідома або заблокована пошта — без листа й без помилки; підтвердження для них не проходить")
    void resetForUnknownOrBlockedEmail() {
        OffsetDateTime now = OffsetDateTime.now(clock);
        users.save(new User(UUID.randomUUID(), "blocked@ukma.edu.ua", FAST_BCRYPT.encode("password123"),
                UserStatus.BLOCKED, false, null, now, now));

        assertThatNoException().isThrownBy(() -> service.requestPasswordReset("nobody@ukma.edu.ua"));
        assertThatNoException().isThrownBy(() -> service.requestPasswordReset("blocked@ukma.edu.ua"));
        assertThat(sentCodes).isEmpty();
        assertThatThrownBy(() -> service.resetPassword("blocked@ukma.edu.ua", "123456", "new-password-456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.ACCOUNT_BLOCKED));
        assertThatThrownBy(() -> service.resetPassword("nobody@ukma.edu.ua", "123456", "new-password-456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
    }

    @Test
    @DisplayName("FR-065 + FR-003: 5 неправильних спроб або 15 хв — і код скидання більше не діє, пароль старий")
    void resetCodeHasAttemptsAndTtl() {
        registerAndVerify();
        service.requestPasswordReset(EMAIL);
        String code = lastCode();
        String wrong = "000000".equals(code) ? "111111" : "000000";
        for (int i = 0; i < PROPERTIES.codeAttempts(); i++) {
            assertThatThrownBy(() -> service.resetPassword(EMAIL, wrong, "new-password-456"))
                    .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.INVALID_VERIFICATION_CODE));
        }
        assertThatThrownBy(() -> service.resetPassword(EMAIL, code, "new-password-456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_CODE_EXPIRED));

        clock.advance(Duration.ofSeconds(61));
        service.requestPasswordReset(EMAIL);
        String fresh = lastCode();
        clock.advance(Duration.ofMinutes(15));
        assertThatThrownBy(() -> service.resetPassword(EMAIL, fresh, "new-password-456"))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.VERIFICATION_CODE_EXPIRED));
        assertThat(FAST_BCRYPT.matches("password123", passwordHash())).isTrue();
    }

    @Test
    @DisplayName("FR-065: новий код скидання не частіше ніж раз на хвилину")
    void resetRequestCooldown() {
        registerAndVerify();
        service.requestPasswordReset(EMAIL);

        assertThatThrownBy(() -> service.requestPasswordReset(EMAIL))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.TOO_MANY_REQUESTS));
        clock.advance(Duration.ofSeconds(61));
        service.requestPasswordReset(EMAIL);

        assertThat(sentCodes).hasSize(3);
    }

    @Test
    @DisplayName("FR-065: непідтверджений акаунт після скидання стає активним — код підтверджує пошту")
    void resetActivatesPendingAccount() {
        service.register(EMAIL, "password123");
        clock.advance(Duration.ofSeconds(61));
        service.requestPasswordReset(EMAIL);

        service.resetPassword(EMAIL, lastCode(), "new-password-456");

        assertThat(users.findByEmail(EMAIL).orElseThrow().status()).isEqualTo(UserStatus.ACTIVE);
        assertThat(FAST_BCRYPT.matches("new-password-456", passwordHash())).isTrue();
    }

    @Test
    @DisplayName("FR-069: ім'я та прізвище при реєстрації необов'язкові й зберігаються обрізаними")
    void registersWithOptionalNames() {
        User named = service.register(EMAIL, "password123", "  Теодора ", " Гречко ");
        User anonymous = service.register("other@ukma.edu.ua", "password123");

        assertThat(named.fullName()).isEqualTo("Теодора Гречко");
        assertThat(anonymous.firstName()).isNull();
        assertThat(anonymous.fullName()).isNull();
    }

    /** Сховище, запис у яке можна «зламати» посеред тесту: збій БД після того, як код згенеровано. */
    static class FlakyUsers extends InMemoryUserRepository {
        boolean failSaves;

        @Override
        public User save(User user) {
            if (failSaves) {
                throw new IllegalStateException("db down");
            }
            return super.save(user);
        }
    }

    private static void await(CountDownLatch latch) {
        try {
            if (!latch.await(5, TimeUnit.SECONDS)) {
                throw new AssertionError("тест не відпустив «повільний лист» за 5 с");
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }

    @Test
    @DisplayName("R9: лист іде, коли його код уже збережено — для реєстрації, повторного коду й скидання")
    void mailIsSentOnlyAfterCodeIsStored() {
        List<Boolean> storedWhenSent = new ArrayList<>();
        CodeSender checking = (email, code) -> {
            User stored = users.findByEmail(email).orElse(null);
            storedWhenSent.add(stored != null && FAST_BCRYPT.matches(code, stored.verification().codeHash()));
            sentCodes.add(code);
        };
        service = new RegistrationService(users, FAST_BCRYPT, checking, PROPERTIES, clock);

        service.register(EMAIL, "password123");
        clock.advance(Duration.ofSeconds(61));
        service.resendCode(EMAIL);
        clock.advance(Duration.ofSeconds(61));
        service.requestPasswordReset(EMAIL);

        assertThat(storedWhenSent).containsExactly(true, true, true);
    }

    @Test
    @DisplayName("R9: запис у БД не вдався → листа немає (ні при реєстрації, ні при повторному коді, ні при скиданні)")
    void storageFailureSendsNoMail() {
        FlakyUsers flaky = new FlakyUsers();
        service = new RegistrationService(flaky, FAST_BCRYPT, (email, code) -> sentCodes.add(code), PROPERTIES,
                clock);
        service.register(EMAIL, "password123");
        String validCode = lastCode();
        clock.advance(Duration.ofSeconds(61));
        flaky.failSaves = true;

        assertThatThrownBy(() -> service.register("other@ukma.edu.ua", "password123"))
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.resendCode(EMAIL)).isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> service.requestPasswordReset(EMAIL)).isInstanceOf(IllegalStateException.class);

        assertThat(sentCodes).containsExactly(validCode);
        flaky.failSaves = false;
        service.verify(EMAIL, validCode);
        assertThat(flaky.findByEmail(EMAIL).orElseThrow().isActive()).isTrue();
    }

    @Test
    @DisplayName("R9: скидання пароля — лист не пішов → код скасовано, повторити можна одразу")
    void passwordResetMailFailureCanBeRetriedAtOnce() {
        service.register(EMAIL, "password123");
        service.verify(EMAIL, lastCode());
        RegistrationService failing = new RegistrationService(users, FAST_BCRYPT, (email, code) -> {
            throw new ApiException(ErrorCode.MAIL_UNAVAILABLE, "smtp down");
        }, PROPERTIES, clock);

        assertThatThrownBy(() -> failing.requestPasswordReset(EMAIL))
                .satisfies(e -> assertThat(codeOf(e)).isEqualTo(ErrorCode.MAIL_UNAVAILABLE));
        assertThat(users.findByEmail(EMAIL).orElseThrow().verification()).isNull();

        assertThatNoException().isThrownBy(() -> service.requestPasswordReset(EMAIL));
        assertThat(sentCodes).hasSize(2);
    }

    @Test
    @DisplayName("R9: повільний лист не тримає монітор — підтвердження іншої пошти проходить, поки він іде")
    void slowMailDoesNotBlockOtherUsers() throws InterruptedException {
        service.register("other@ukma.edu.ua", "password123");
        String otherCode = lastCode();
        CountDownLatch sending = new CountDownLatch(1);
        CountDownLatch release = new CountDownLatch(1);
        RegistrationService slow = new RegistrationService(users, FAST_BCRYPT, (email, code) -> {
            sending.countDown();
            await(release);
        }, PROPERTIES, clock);
        Thread registration = new Thread(() -> slow.register(EMAIL, "password123"));
        registration.start();
        try {
            assertThat(sending.await(5, TimeUnit.SECONDS)).isTrue();
            // той самий екземпляр сервісу: якби лист ішов під монітором, verify чекав би на нього
            assertTimeoutPreemptively(Duration.ofSeconds(2), () -> slow.verify("other@ukma.edu.ua", otherCode));
        } finally {
            release.countDown();
            registration.join(TimeUnit.SECONDS.toMillis(5));
        }

        assertThat(users.findByEmail("other@ukma.edu.ua").orElseThrow().isActive()).isTrue();
        assertThat(users.findByEmail(EMAIL)).isPresent();
    }
}