-- 意思決定テーブルを作成します（INF-BL-05 意思決定）。
CREATE TABLE undecided_ag.decisions (
    id BIGINT PRIMARY KEY,
    scrum_team_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    rationale TEXT NOT NULL,
    decider_employee_id BIGINT NOT NULL,
    impact_scope TEXT,
    recorder_employee_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.decisions IS '意思決定';
COMMENT ON COLUMN undecided_ag.decisions.scrum_team_id IS '所属するスクラムチームID';
COMMENT ON COLUMN undecided_ag.decisions.content IS '決定内容';
COMMENT ON COLUMN undecided_ag.decisions.rationale IS '根拠';
COMMENT ON COLUMN undecided_ag.decisions.decider_employee_id IS '決定者の従業員ID';
COMMENT ON COLUMN undecided_ag.decisions.impact_scope IS '影響範囲';
COMMENT ON COLUMN undecided_ag.decisions.recorder_employee_id IS '記録した従業員ID（プロダクトオーナー）';
