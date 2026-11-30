-- 課題テーブルに状態と緊急度を追加します（INF-BL-12、#1104）。
ALTER TABLE undecided_ag.registered_issues ADD COLUMN status VARCHAR(20) NOT NULL DEFAULT 'OPEN';
ALTER TABLE undecided_ag.registered_issues ADD COLUMN urgency VARCHAR(10);

COMMENT ON COLUMN undecided_ag.registered_issues.status IS '状態（VAR-BL-06 課題ステータス）';
COMMENT ON COLUMN undecided_ag.registered_issues.urgency IS '緊急度（VAR-BL-07 緊急度レベル）';
