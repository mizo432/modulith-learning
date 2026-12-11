-- タスク（INF-SP-10）に優先順位と完了日時を追加し、タスク割り当て（INF-SP-11）のテーブルを作成します
-- （UC-SP-021 Urgentタスクを更新する、Issue #1078）。
-- 優先順位は任意で、数値が小さいほど優先度が高く、最小値は Task.PRIORITY_MIN（1）です。
-- 担当者はタスクと 1 対多の対応表で持ちます（BUC-SP-06、情報ER図）。tasks は同じスキーマのため FK を張ります。
-- employee_id は他事業領域の従業員への ID 参照のため FK は張りません。
ALTER TABLE undecided_ag.tasks
    ADD COLUMN priority     INTEGER CHECK (priority >= 1),
    ADD COLUMN completed_at TIMESTAMP;

COMMENT ON COLUMN undecided_ag.tasks.priority IS '優先順位（任意、1以上。数値が小さいほど優先度が高い）';
COMMENT ON COLUMN undecided_ag.tasks.completed_at IS '完了日時。完了へ遷移するまでは null';

CREATE TABLE undecided_ag.task_assignments
(
    id          BIGINT    NOT NULL PRIMARY KEY,
    task_id     BIGINT    NOT NULL REFERENCES undecided_ag.tasks (id),
    employee_id BIGINT    NOT NULL,
    assigned_at TIMESTAMP NOT NULL,
    created_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uk_task_assignments_task_employee UNIQUE (task_id, employee_id)
);

COMMENT ON TABLE undecided_ag.task_assignments IS 'タスク割り当て（INF-SP-11）';
COMMENT ON COLUMN undecided_ag.task_assignments.id IS 'タスク割り当ての一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.task_assignments.task_id IS '割り当て先のタスクのID';
COMMENT ON COLUMN undecided_ag.task_assignments.employee_id IS '担当者（従業員）のID';
COMMENT ON COLUMN undecided_ag.task_assignments.assigned_at IS '割り当て日時';
COMMENT ON COLUMN undecided_ag.task_assignments.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.task_assignments.updated_at IS '更新日時';
