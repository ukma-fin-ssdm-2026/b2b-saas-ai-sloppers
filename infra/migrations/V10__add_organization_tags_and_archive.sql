-- Архівування організацій (FR-015) і теги каталогу (FR-014, FR-016, FR-019).

-- Не порожнє — організація в архіві: її немає в каталозі, а її подій — у дайджесті.
-- Поле, а не статус: архів не змінює інших правил, а час архівування корисний адміну.
ALTER TABLE organization ADD COLUMN archived_at timestamptz;

-- Словник тегів. Бекенд нормалізує назву (нижній регістр, одинарні пробіли), тож UNIQUE (name)
-- не пропускає «дебати» й «Дебати» як різні теги (див. data-model.md).
CREATE TABLE tag (
    id   uuid        PRIMARY KEY,
    name varchar(30) NOT NULL,
    CONSTRAINT tag_name_key UNIQUE (name),
    CONSTRAINT tag_name_length CHECK (char_length(name) BETWEEN 2 AND 30)
);

-- Зв'язок багато-до-багатьох. Видалення організації прибирає її зв'язки, сам тег лишається в словнику.
CREATE TABLE organization_tag (
    organization_id uuid NOT NULL REFERENCES organization(id) ON DELETE CASCADE,
    tag_id          uuid NOT NULL REFERENCES tag(id) ON DELETE CASCADE,
    PRIMARY KEY (organization_id, tag_id)
);
-- первинний ключ починається з organization_id; цей індекс — для пошуку «організації з тегом»
-- (FR-019) і каскаду при видаленні тегу
CREATE INDEX organization_tag_tag_idx ON organization_tag (tag_id);

ALTER TABLE tag              ENABLE ROW LEVEL SECURITY;
ALTER TABLE organization_tag ENABLE ROW LEVEL SECURITY;
