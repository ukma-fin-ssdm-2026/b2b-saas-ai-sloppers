package ua.edu.ukma.community.auth;

import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import ua.edu.ukma.community.common.error.ApiException;
import ua.edu.ukma.community.common.error.ErrorCode;
import ua.edu.ukma.community.common.error.FieldViolation;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.BiConsumer;


@Service
public class RegistrationService {

    private static final int CODE_BOUND = 1_000_000;

    private final UserRepository users;
    private final PasswordEncoder passwords;
    private final CodeSender codeSender;
    private final AuthProperties properties;
    private final Clock clock;
    private final SecureRandom random = new SecureRandom();

    public RegistrationService(UserRepository users, PasswordEncoder passwords, CodeSender codeSender,
                               AuthProperties properties, Clock clock) {
        this.users = users;
        this.passwords = passwords;
        this.codeSender = codeSender;
        this.properties = properties;
        this.clock = clock;
    }


    public User register(String rawEmail, String password) {
        return register(rawEmail, password, null, null);
    }

    /** FR-001, FR-002; ім'я та прізвище необов'язкові (FR-069), їх можна задати й пізніше. */
    public User register(String rawEmail, String password, String firstName, String lastName) {
        PendingDelivery pending = savePendingUser(rawEmail, password, firstName, lastName);
        deliver(pending, codeSender::send);
        return pending.saved();
    }

    private synchronized PendingDelivery savePendingUser(String rawEmail, String password, String firstName,
                                                         String lastName) {
        String email = Emails.normalize(rawEmail);
        if (!Emails.hasDomain(email, properties.allowedDomain())) {
            throw new ApiException(ErrorCode.VALIDATION_ERROR, "Запит містить невалідні поля",
                    List.of(new FieldViolation("email",
                            "Реєстрація лише з університетською поштою @" + properties.allowedDomain(), rawEmail)));
        }
        if (users.findByEmail(email).isPresent()) {
            throw new ApiException(ErrorCode.EMAIL_ALREADY_REGISTERED,
                    "Акаунт з цією поштою вже існує. Увійдіть або запросіть код підтвердження повторно");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        String code = newCode();
        User user = new User(UUID.randomUUID(), email, passwords.encode(password), UserStatus.PENDING,
                properties.isAdminEmail(email), verification(code, now), now, now,
                Names.normalize(firstName), Names.normalize(lastName));
        return new PendingDelivery(users.save(user), code, null, true);
    }

    public synchronized void verify(String rawEmail, String code) {
        String email = Emails.normalize(rawEmail);
        User user = users.findByEmail(email).orElseThrow(RegistrationService::invalidCode);
        if (user.isActive()) {
            throw new ApiException(ErrorCode.ACCOUNT_ALREADY_VERIFIED, "Пошту вже підтверджено, можна входити");
        }
        if (user.status() == UserStatus.BLOCKED) {
            throw new ApiException(ErrorCode.ACCOUNT_BLOCKED, "Акаунт заблоковано");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        checkCode(user, code, now);
        users.save(user.activated(now));
    }

    public void resendCode(String rawEmail) {
        prepareResend(rawEmail).ifPresent(pending -> deliver(pending, codeSender::send));
    }

    private synchronized Optional<PendingDelivery> prepareResend(String rawEmail) {
        User user = users.findByEmail(Emails.normalize(rawEmail)).orElse(null);
        if (user == null || user.status() != UserStatus.PENDING) {
            return Optional.empty();
        }
        return Optional.of(replaceCode(user));
    }

    /**
     * Скидання пароля, крок 1 (FR-065): надсилає код на пошту. Для невідомої чи заблокованої пошти тихо
     * нічого не робить, щоб відповідь не розкривала, які пошти зареєстровані. Код займає те саме місце,
     * що й код підтвердження, тож у непідтвердженого акаунта він замінює попередній.
     */
    public void requestPasswordReset(String rawEmail) {
        preparePasswordReset(rawEmail).ifPresent(pending -> deliver(pending, codeSender::sendPasswordReset));
    }

    private synchronized Optional<PendingDelivery> preparePasswordReset(String rawEmail) {
        User user = users.findByEmail(Emails.normalize(rawEmail)).orElse(null);
        if (user == null || user.status() == UserStatus.BLOCKED) {
            return Optional.empty();
        }
        return Optional.of(replaceCode(user));
    }

    /** Скидання пароля, крок 2 (FR-065): правильний код із листа замінює пароль. */
    public synchronized void resetPassword(String rawEmail, String code, String newPassword) {
        String email = Emails.normalize(rawEmail);
        User user = users.findByEmail(email).orElseThrow(RegistrationService::invalidCode);
        if (user.status() == UserStatus.BLOCKED) {
            throw new ApiException(ErrorCode.ACCOUNT_BLOCKED, "Акаунт заблоковано");
        }
        OffsetDateTime now = OffsetDateTime.now(clock);
        checkCode(user, code, now);
        users.save(user.withNewPassword(passwords.encode(newPassword), now));
    }

    /** Новий код замість поточного (з перевіркою паузи між листами); викликається під монітором. */
    private PendingDelivery replaceCode(User user) {
        OffsetDateTime now = OffsetDateTime.now(clock);
        requireCooldownPassed(user, now);
        String code = newCode();
        User saved = users.save(user.withVerification(verification(code, now), now));
        return new PendingDelivery(saved, code, user.verification(), false);
    }

    /**
     * Лист з кодом — лише після того, як код збережено, і поза монітором сервісу (R9): якщо запис у БД
     * не вдався, листа з кодом-привидом не буде, а повільний SMTP не тримає в черзі всі реєстрації.
     * Якщо ж не пішов лист, збережений код відкочується: новий акаунт видаляється (зареєструватися знову
     * можна без 409), а при повторному запиті повертається попередній код — він і далі діє, і пауза між
     * листами не заважає спробувати ще раз.
     */
    private void deliver(PendingDelivery pending, BiConsumer<String, String> channel) {
        try {
            channel.accept(pending.saved().email(), pending.code());
        } catch (RuntimeException e) {
            try {
                rollBack(pending);
            } catch (RuntimeException rollbackFailure) {
                e.addSuppressed(rollbackFailure);
            }
            throw e;
        }
    }

    /** Відкочує лише якщо в БД досі саме цей код: паралельний запит міг уже видати новий. */
    private synchronized void rollBack(PendingDelivery pending) {
        byte[] issuedHash = hashBytes(pending.saved().verification());
        users.findById(pending.saved().id())
                .filter(current -> current.verification() != null
                        // порівняння за сталий час: SpotBugs UNSAFE_HASH_EQUALS; тут це не атака, а звичка
                        && MessageDigest.isEqual(hashBytes(current.verification()), issuedHash))
                .ifPresent(current -> {
                    if (pending.newAccount()) {
                        users.deletePending(current.id());
                    } else {
                        users.save(current.withVerification(pending.previous(), OffsetDateTime.now(clock)));
                    }
                });
    }

    private static byte[] hashBytes(VerificationCode code) {
        return code.codeHash().getBytes(StandardCharsets.UTF_8);
    }

    /** Спільна перевірка коду для підтвердження пошти й скидання пароля: строк, спроби, збіг (FR-003). */
    private void checkCode(User user, String code, OffsetDateTime now) {
        VerificationCode current = user.verification();
        if (current == null || !current.usable(now)) {
            throw new ApiException(ErrorCode.VERIFICATION_CODE_EXPIRED,
                    "Код прострочений або вичерпано спроби. Запросіть новий код");
        }
        if (code == null || !passwords.matches(code.trim(), current.codeHash())) {
            VerificationCode failed = current.withFailedAttempt();
            users.save(user.withVerification(failed, now));
            throw new ApiException(ErrorCode.INVALID_VERIFICATION_CODE, "Неправильний код",
                    List.of(new FieldViolation("code", "Залишилось спроб: " + failed.attemptsLeft(), null)));
        }
    }

    private void requireCooldownPassed(User user, OffsetDateTime now) {
        VerificationCode current = user.verification();
        if (current != null && now.isBefore(current.sentAt().plus(properties.resendCooldown()))) {
            long wait = Duration.between(now, current.sentAt().plus(properties.resendCooldown())).toSeconds() + 1;
            throw new ApiException(ErrorCode.TOO_MANY_REQUESTS,
                    "Новий код можна запросити через " + wait + " с");
        }
    }

    private VerificationCode verification(String code, OffsetDateTime now) {
        return new VerificationCode(passwords.encode(code), now.plus(properties.codeTtl()),
                properties.codeAttempts(), now);
    }

    private String newCode() {
        return String.format("%06d", random.nextInt(CODE_BOUND));
    }

    private static ApiException invalidCode() {
        return new ApiException(ErrorCode.INVALID_VERIFICATION_CODE, "Неправильний код");
    }

    /**
     * Код уже в БД, лист ще не надіслано: усе, що потрібно для відкату (R9).
     *
     * @param previous   код, який був до цього; {@code null} для нового акаунта
     * @param newAccount акаунт створено щойно — відкат його видаляє
     */
    private record PendingDelivery(User saved, String code, VerificationCode previous, boolean newAccount) {
    }
}
