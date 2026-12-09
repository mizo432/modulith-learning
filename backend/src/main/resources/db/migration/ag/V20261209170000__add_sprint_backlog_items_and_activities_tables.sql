-- Sprint Backlog項目（INF-SP-03）とアクティビティ（INF-SP-07）のテーブルを作成します（UC-SP-008、Issue #1066）。
-- sprints テーブルはスキーマ未指定で作成されているため FK は張らず、sprint_id は ID 参照とします。
CREATE TABLE undecided_ag.sprint_backlog_items
(
    id               BIGINT        NOT NULL PRIMARY KEY,
    sprint_id        BIGINT        NOT NULL,
    backlog_item_id  BIGINT        NOT NULL,
    work_description VARCHAR(2000),
    status           VARCHAR(20)   NOT NULL DEFAULT 'TODO',
    assignee_id      BIGINT,
    version          BIGINT        NOT NULL DEFAULT 0,
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at       TIMESTAMP
);

CREATE INDEX idx_sprint_backlog_items_sprint ON undecided_ag.sprint_backlog_items (sprint_id);

COMMENT ON TABLE undecided_ag.sprint_backlog_items IS 'Sprint Backlog項目（INF-SP-03）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.id IS 'Sprint Backlog項目の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.sprint_id IS '対象スプリントのID';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.backlog_item_id IS '関連するバックログ項目のID';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.work_description IS '作業内容';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.status IS '作業状態（TODO, IN_PROGRESS, IN_REVIEW, DONE）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.assignee_id IS '担当者のID。nullの場合は未割り当て';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.sprint_backlog_items.deleted_at IS '論理削除日時。nullの場合は未削除';

CREATE TABLE undecided_ag.activities
(
    id             BIGINT        NOT NULL PRIMARY KEY,
    sprint_id      BIGINT        NOT NULL,
    actor_id       BIGINT        NOT NULL,
    activity_type  VARCHAR(30)   NOT NULL,
    description    VARCHAR(2000),
    target_item_id BIGINT,
    created_at     TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_activities_sprint ON undecided_ag.activities (sprint_id);

COMMENT ON TABLE undecided_ag.activities IS 'アクティビティ（INF-SP-07）';
COMMENT ON COLUMN undecided_ag.activities.id IS 'アクティビティの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.activities.sprint_id IS '対象スプリントのID';
COMMENT ON COLUMN undecided_ag.activities.actor_id IS 'アクティビティを実行した従業員のID';
COMMENT ON COLUMN undecided_ag.activities.activity_type IS 'アクティビティの種類（BOARD_UPDATED など）';
COMMENT ON COLUMN undecided_ag.activities.description IS 'アクティビティの説明';
COMMENT ON COLUMN undecided_ag.activities.target_item_id IS '対象となるSprint Backlog項目のID';
COMMENT ON COLUMN undecided_ag.activities.created_at IS '作成日時';
