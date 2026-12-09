-- 障害（INF-SP-04）のテーブルを作成します（UC-SP-009、Issue #1067）。
-- sprints テーブルはスキーマ未指定で作成されているため FK は張らず、sprint_id は ID 参照とします。
CREATE TABLE undecided_ag.impediments
(
    id          BIGINT        NOT NULL PRIMARY KEY,
    sprint_id   BIGINT        NOT NULL,
    title       VARCHAR(200)  NOT NULL,
    description VARCHAR(1000) NOT NULL,
    impact      VARCHAR(1000),
    assignee_id BIGINT,
    status      VARCHAR(20)   NOT NULL DEFAULT 'NEW',
    resolved_at TIMESTAMP,
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at  TIMESTAMP
);

CREATE INDEX idx_impediments_sprint ON undecided_ag.impediments (sprint_id);

COMMENT ON TABLE undecided_ag.impediments IS '障害（INF-SP-04）';
COMMENT ON COLUMN undecided_ag.impediments.id IS '障害の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.impediments.sprint_id IS '対象スプリントのID';
COMMENT ON COLUMN undecided_ag.impediments.title IS '障害のタイトル（200文字以内）';
COMMENT ON COLUMN undecided_ag.impediments.description IS '阻害要因（1000文字以内）';
COMMENT ON COLUMN undecided_ag.impediments.impact IS '影響範囲（1000文字以内）';
COMMENT ON COLUMN undecided_ag.impediments.assignee_id IS '担当者の従業員ID。nullの場合は未割り当て';
COMMENT ON COLUMN undecided_ag.impediments.status IS '状態（NEW, IN_PROGRESS, RESOLVED）';
COMMENT ON COLUMN undecided_ag.impediments.resolved_at IS '解消日時';
COMMENT ON COLUMN undecided_ag.impediments.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.impediments.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.impediments.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.impediments.deleted_at IS '論理削除日時。nullの場合は未削除';
