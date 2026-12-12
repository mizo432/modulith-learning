-- Sprint Scope Change（INF-SP-13）のテーブルを作成します（UC-SP-024 Sprint Scope Changeを記録する、Issue #1081）。
-- Urgent タスクの追加・削除による Sprint 範囲の変更を1行で記録します（BUC-SP-06 制約3）。変更種別はコード値 ADD・REMOVE だけを
-- 許可します（ADR-003）。列の長さは SprintScopeChange の定数（CHANGE_TYPE_MAX_LENGTH、REASON_MAX_LENGTH）と一致させます。
-- tasks は同じスキーマのため FK を張ります。sprints はスキーマ未指定で作成されているため sprint_id は ID 参照とし、
-- changed_by は他事業領域の従業員への ID 参照のため FK は張りません。
CREATE TABLE undecided_ag.sprint_scope_changes
(
    id          BIGINT        NOT NULL PRIMARY KEY,
    sprint_id   BIGINT        NOT NULL,
    task_id     BIGINT        NOT NULL REFERENCES undecided_ag.tasks (id),
    change_type VARCHAR(20)   NOT NULL CHECK (change_type IN ('ADD', 'REMOVE')),
    reason      VARCHAR(1000),
    changed_by  BIGINT        NOT NULL,
    changed_at  TIMESTAMP     NOT NULL,
    version     BIGINT        NOT NULL DEFAULT 0,
    created_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP
);

CREATE INDEX idx_sprint_scope_changes_sprint ON undecided_ag.sprint_scope_changes (sprint_id);
CREATE INDEX idx_sprint_scope_changes_task ON undecided_ag.sprint_scope_changes (task_id);

COMMENT ON TABLE undecided_ag.sprint_scope_changes IS 'Sprint Scope Change（INF-SP-13）';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.id IS '記録の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.sprint_id IS '対象スプリントのID';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.task_id IS '対象タスクのID';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.change_type IS '変更種別（ADD, REMOVE）';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.reason IS '理由（任意、1000文字以内）';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.changed_by IS '記録した従業員のID';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.changed_at IS '記録日時';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_scope_changes.updated_at IS '更新日時';
