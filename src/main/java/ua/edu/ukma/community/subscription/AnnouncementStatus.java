package ua.edu.ukma.community.subscription;

/** Стан листа підписнику про нову подію (R6). */
public enum AnnouncementStatus {
    /** Чекає відправки чи повторної спроби. */
    PENDING,
    SENT,
    /** Спроби вичерпано; лишається в таблиці для розбору. */
    FAILED,
    /** Подію зняли з публікації чи архівували до відправки. */
    CANCELLED
}
