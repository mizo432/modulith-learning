-- 課題テーブルを作成します（INF-BL-03 課題、UC-BL-001）。
CREATE TABLE undecided_ag.registered_issues (
    id BIGINT PRIMARY KEY,
    scrum_team_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    details TEXT NOT NULL,
    impact TEXT,
    background TEXT,
    registrant_employee_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.registered_issues IS '課題';
COMMENT ON COLUMN undecided_ag.registered_issues.scrum_team_id IS '所属するスクラムチームID';
COMMENT ON COLUMN undecided_ag.registered_issues.title IS '課題名';
COMMENT ON COLUMN undecided_ag.registered_issues.details IS '詳細';
COMMENT ON COLUMN undecided_ag.registered_issues.impact IS '影響';
COMMENT ON COLUMN undecided_ag.registered_issues.background IS '背景';
COMMENT ON COLUMN undecided_ag.registered_issues.registrant_employee_id IS '登録した従業員ID';
