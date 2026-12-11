-- Sprint Review の Review議題（INF-SR-03、UC-SR-004、Issue #1085）を保存するテーブルを作成します。
-- 物理モデルに保存先がないため、Sprint Review 集約の子テーブルとして新設します。
-- 必須議題（Sprint Goalの確認・成果デモ、UC-SR-004 制約1）を議題名ではなく区分のコード値で判定するため（ADR-003）、
-- INF-SR-03 にない区分（agenda_type）を持たせます。
-- 議題名の最大文字数 200 は ReviewAgenda.TITLE_MAX_LENGTH、区分の最大文字数 20 は ReviewAgenda.AGENDA_TYPE_MAX_LENGTH と一致させます。
-- 順序はその場の更新で入れ替えるため（UC-SR-004 代替フロー3a）、display_order には一意制約を付けません。
CREATE TABLE undecided_ag.sprint_review_agenda_items
(
    id               BIGINT       NOT NULL PRIMARY KEY,
    sprint_review_id BIGINT       NOT NULL,
    agenda_type      VARCHAR(20)  NOT NULL,
    title            VARCHAR(200) NOT NULL,
    display_order    INTEGER      NOT NULL,
    description      TEXT,
    created_at       TIMESTAMP    NOT NULL,
    CONSTRAINT fk_sprint_review_agenda_items_review FOREIGN KEY (sprint_review_id) REFERENCES undecided_ag.sprint_reviews (id),
    CONSTRAINT uk_sprint_review_agenda_items_title UNIQUE (sprint_review_id, title),
    CONSTRAINT ck_sprint_review_agenda_items_type CHECK (agenda_type IN ('SPRINT_GOAL_CHECK', 'INCREMENT_DEMO', 'OTHER')),
    CONSTRAINT ck_sprint_review_agenda_items_order CHECK (display_order >= 1)
);

COMMENT ON TABLE undecided_ag.sprint_review_agenda_items IS 'Sprint ReviewのReview議題（INF-SR-03）';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.id IS '議題の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.sprint_review_id IS 'Sprint ReviewのID';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.agenda_type IS '議題の区分（SPRINT_GOAL_CHECK: Sprint Goalの確認、INCREMENT_DEMO: 成果デモ、OTHER: その他）';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.title IS '議題名（Sprint Review内で一意）';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.display_order IS '順序（1から、Reviewの進行順）';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.description IS '説明';
COMMENT ON COLUMN undecided_ag.sprint_review_agenda_items.created_at IS '作成日時';
