-- タスク（INF-SP-10）のテーブルを作成します（UC-SP-020 Urgentタスクを登録する、Issue #1077）。
-- タスクは Sprint に直接所属します（BUC-SP-06 制約1・2）。sprints テーブルはスキーマ未指定で作成されているため FK は張らず、
-- sprint_id は ID 参照とします。列の長さは Task の定数（TITLE_MAX_LENGTH、DESCRIPTION_MAX_LENGTH、
-- TASK_TYPE_MAX_LENGTH、STATUS_MAX_LENGTH）と一致させます。
CREATE TABLE undecided_ag.tasks
(
    id          BIGINT        NOT NULL PRIMARY KEY,
    sprint_id   BIGINT        NOT NULL,
    title       VARCHAR(200)  NOT NULL,
    description VARCHAR(2000),
    task_type   VARCHAR(20)   NOT NULL,
    status      VARCHAR(20)   NOT NULL DEFAULT 'TODO',
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at  TIMESTAMP
);

CREATE INDEX idx_tasks_sprint ON undecided_ag.tasks (sprint_id);

COMMENT ON TABLE undecided_ag.tasks IS 'タスク（INF-SP-10）';
COMMENT ON COLUMN undecided_ag.tasks.id IS 'タスクの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.tasks.sprint_id IS '所属するスプリントのID';
COMMENT ON COLUMN undecided_ag.tasks.title IS 'タスクのタイトル（200文字以内）';
COMMENT ON COLUMN undecided_ag.tasks.description IS 'タスクの説明（任意、2000文字以内）';
COMMENT ON COLUMN undecided_ag.tasks.task_type IS 'タスク種類（STORY, URGENT, TECH_DEBT, MAINTENANCE, INVESTIGATION）';
COMMENT ON COLUMN undecided_ag.tasks.status IS '状態（TODO, IN_PROGRESS, IN_REVIEW, DONE）';
COMMENT ON COLUMN undecided_ag.tasks.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.tasks.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.tasks.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.tasks.deleted_at IS '論理削除日時。nullの場合は未削除';
