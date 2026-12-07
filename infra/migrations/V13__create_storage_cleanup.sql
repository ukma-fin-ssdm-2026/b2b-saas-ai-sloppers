-- Файли в Supabase Storage, які не вдалося видалити з першого разу (Lab 09, R7).
-- Раніше невдале видалення лише писалося в WARN, і файл назавжди лишався в публічному бакеті:
-- «прибраний» постер чи логотип і далі відкривався за прямим посиланням. Тепер він стає рядком
-- тут, і фонова задача повторює видалення з наростаючою паузою; успіх прибирає рядок.
CREATE TABLE storage_cleanup (
    id               uuid           PRIMARY KEY,
    -- FILE — один файл за публічним URL; FOLDER — уся папка (видалена організація)
    kind             varchar(10)    NOT NULL CHECK (kind IN ('FILE', 'FOLDER')),
    target           varchar(1000)  NOT NULL,
    -- FAILED — спроби вичерпано, лишається для ручного розбору в Supabase Dashboard
    status           varchar(20)    NOT NULL CHECK (status IN ('PENDING', 'FAILED')),
    attempts         integer        NOT NULL DEFAULT 0 CHECK (attempts >= 0),
    next_attempt_at  timestamptz    NOT NULL,
    last_error       varchar(500),
    created_at       timestamptz    NOT NULL DEFAULT now(),
    updated_at       timestamptz    NOT NULL DEFAULT now(),
    CONSTRAINT storage_cleanup_once UNIQUE (kind, target)
);

CREATE INDEX storage_cleanup_due_idx ON storage_cleanup (next_attempt_at) WHERE status = 'PENDING';

ALTER TABLE storage_cleanup ENABLE ROW LEVEL SECURITY;
