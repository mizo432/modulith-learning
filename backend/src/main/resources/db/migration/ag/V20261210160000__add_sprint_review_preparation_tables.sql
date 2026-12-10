-- Sprint Review の準備内容（UC-SR-002、Issue #1083）を保存するテーブルを作成します。
-- 成果は既存の sprint_reviews.summary（TEXT NULL）に保存します。
-- デモ対象インクリメント（INF-SR-04）と、完了していない Sprint Backlog 項目の理由（UC-SR-002 代替フロー4a・制約2）は
-- 物理モデルに保存先がないため、Sprint Review 集約の子テーブルとして新設します。
-- Sprint Backlog 項目（sprint_backlog_items）は他モジュール（sprintExecution）の管理対象のため、FK は張らず ID 参照とします。
-- インクリメント名の最大文字数 200 は SprintReviewDemoTarget.INCREMENT_NAME_MAX_LENGTH と一致させます。
CREATE TABLE undecided_ag.sprint_review_demo_targets
(
    id                     BIGINT       NOT NULL PRIMARY KEY,
    sprint_review_id       BIGINT       NOT NULL,
    increment_name         VARCHAR(200) NOT NULL,
    description            TEXT,
    sprint_backlog_item_id BIGINT       NOT NULL,
    CONSTRAINT fk_sprint_review_demo_targets_review FOREIGN KEY (sprint_review_id) REFERENCES undecided_ag.sprint_reviews (id),
    CONSTRAINT uk_sprint_review_demo_targets_name UNIQUE (sprint_review_id, increment_name)
);

COMMENT ON TABLE undecided_ag.sprint_review_demo_targets IS 'Sprint Reviewのデモ対象インクリメント（INF-SR-04）';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.id IS 'デモ対象の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.sprint_review_id IS 'Sprint ReviewのID';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.increment_name IS 'インクリメント名（Sprint Review内で一意）';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.description IS '説明';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.sprint_backlog_item_id IS 'デモ対象のSprint Backlog項目のID（完了の項目のみ）';

CREATE TABLE undecided_ag.sprint_review_incomplete_items
(
    id                     BIGINT NOT NULL PRIMARY KEY,
    sprint_review_id       BIGINT NOT NULL,
    sprint_backlog_item_id BIGINT NOT NULL,
    reason                 TEXT   NOT NULL,
    CONSTRAINT fk_sprint_review_incomplete_items_review FOREIGN KEY (sprint_review_id) REFERENCES undecided_ag.sprint_reviews (id),
    CONSTRAINT uk_sprint_review_incomplete_items_item UNIQUE (sprint_review_id, sprint_backlog_item_id)
);

COMMENT ON TABLE undecided_ag.sprint_review_incomplete_items IS 'Sprint Reviewで確認した未完了のSprint Backlog項目とその理由（UC-SR-002 4a）';
COMMENT ON COLUMN undecided_ag.sprint_review_incomplete_items.id IS '未完了項目の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_incomplete_items.sprint_review_id IS 'Sprint ReviewのID';
COMMENT ON COLUMN undecided_ag.sprint_review_incomplete_items.sprint_backlog_item_id IS '未完了のSprint Backlog項目のID';
COMMENT ON COLUMN undecided_ag.sprint_review_incomplete_items.reason IS '未完了の理由';
