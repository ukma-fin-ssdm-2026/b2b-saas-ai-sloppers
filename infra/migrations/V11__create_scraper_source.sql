-- Джерела подій для скрейпера (FR-021, FR-022, FR-028).

-- Instagram-акаунт, підключений головою. Єдиний тип — INSTAGRAM (FR-067); колонка type лишається
-- точкою розширення. url — канонічне посилання на профіль (https://www.instagram.com/<username>/),
-- до якого бекенд зводить і @username, і посилання з параметрами. Токенів доступу тут немає (NFR-010).
CREATE TABLE scraper_source (
    id               uuid          PRIMARY KEY,
    organization_id  uuid          NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    type             varchar(20)   NOT NULL CHECK (type IN ('INSTAGRAM')),
    url              varchar(300)  NOT NULL,
    -- вимкнене джерело воркер не опитує, але зібрані з нього події лишаються (FR-022)
    enabled          boolean       NOT NULL DEFAULT true,
    -- результат останнього запуску збору (FR-028, NFR-007): голова бачить, що джерело зламалося
    last_run_at      timestamptz,
    last_run_status  varchar(20)   CHECK (last_run_status IN ('SUCCESS', 'FAILED')),
    last_error       text,
    created_at       timestamptz   NOT NULL DEFAULT now(),
    updated_at       timestamptz   NOT NULL DEFAULT now(),
    -- той самий акаунт не можна підключити двічі, навіть до різних організацій:
    -- інакше скрейпер створював би однакові події кільком організаціям
    CONSTRAINT scraper_source_url_key UNIQUE (type, url),
    CONSTRAINT scraper_source_run_consistent CHECK ((last_run_at IS NULL) = (last_run_status IS NULL))
);

CREATE INDEX scraper_source_org_idx ON scraper_source (organization_id);

-- Досі event.source_id ні на що не посилався. Значення без джерела можуть лишитися лише від ручних
-- експериментів (скрейпера ще не було), тож їх прибираємо, щоб зовнішній ключ став на місце.
UPDATE event SET source_id = NULL
WHERE source_id IS NOT NULL AND source_id NOT IN (SELECT id FROM scraper_source);

-- Видалення джерела не видаляє зібраних з нього подій (FR-022, data-model.md).
ALTER TABLE event
    ADD CONSTRAINT event_source_fkey FOREIGN KEY (source_id) REFERENCES scraper_source(id) ON DELETE SET NULL;
-- окремий індекс для каскаду не потрібен: UNIQUE (source_id, external_post_id) уже починається з source_id

ALTER TABLE scraper_source ENABLE ROW LEVEL SECURITY;
