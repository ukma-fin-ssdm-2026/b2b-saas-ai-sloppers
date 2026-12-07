-- Черга листів підписникам про нову подію (Lab 09, R6).
-- Раніше невдалий лист лише логувався й губився. Тепер кожен лист — рядок: при публікації події
-- він з'являється зі статусом PENDING, фоновий воркер надсилає його й повторює з наростаючою паузою,
-- доки лист не піде (SENT) або не вичерпаються спроби (FAILED). CANCELLED — подію зняли з публікації
-- чи архівували до відправки, тож лист уже не актуальний.
CREATE TABLE announcement (
    id               uuid          PRIMARY KEY,
    event_id         uuid          NOT NULL REFERENCES event(id) ON DELETE CASCADE,
    -- адреса на момент публікації: підписник, який відписався пізніше, лист про цю подію все одно отримає
    email            varchar(320)  NOT NULL,
    status           varchar(20)   NOT NULL CHECK (status IN ('PENDING', 'SENT', 'FAILED', 'CANCELLED')),
    -- спроба рахується, щойно воркер забрав лист: якщо под упав посеред відправки, спроба не загубиться
    attempts         integer       NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    -- для PENDING — коли пробувати знову; поки лист у роботі — до коли інший воркер його не чіпає
    next_attempt_at  timestamptz   NOT NULL,
    last_error       varchar(500),
    created_at       timestamptz   NOT NULL DEFAULT now(),
    updated_at       timestamptz   NOT NULL DEFAULT now(),
    -- повторна публікація тієї самої події не надсилає лист удруге
    CONSTRAINT announcement_once UNIQUE (event_id, email)
);

-- воркер шукає лише листи, які чекають, і лише ті, чий час настав
CREATE INDEX announcement_due_idx ON announcement (next_attempt_at) WHERE status = 'PENDING';

ALTER TABLE announcement ENABLE ROW LEVEL SECURITY;
