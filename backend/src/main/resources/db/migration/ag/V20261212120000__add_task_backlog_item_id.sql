-- タスク（INF-SP-10）に関連する User Story の ID を追加します（UC-SP-023 タスクとUser Storyの関連を設定・解除する、Issue #1080）。
-- 関連は任意のため NULL を許可し、既定値は持ちません（BUC-SP-06 制約2）。
-- User Story は他事業領域（requirementBacklog）の概念のため FK は張らず、ID 参照とします。
ALTER TABLE undecided_ag.tasks
    ADD COLUMN backlog_item_id BIGINT;

CREATE INDEX idx_tasks_backlog_item ON undecided_ag.tasks (backlog_item_id);

COMMENT ON COLUMN undecided_ag.tasks.backlog_item_id IS '関連するUser StoryのID（任意。他事業領域への ID 参照）';
