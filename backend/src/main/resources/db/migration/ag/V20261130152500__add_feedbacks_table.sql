-- フィードバックテーブルを作成します（INF-BL-03 フィードバック、UC-BL-004）。
CREATE TABLE undecided_ag.feedbacks (
    id BIGINT PRIMARY KEY,
    scrum_team_id BIGINT NOT NULL,
    content TEXT NOT NULL,
    rating INTEGER,
    problem_id BIGINT,
    status VARCHAR(20) NOT NULL DEFAULT 'NEW',
    submitter_employee_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.feedbacks IS 'フィードバック';
COMMENT ON COLUMN undecided_ag.feedbacks.scrum_team_id IS '所属するスクラムチームID';
COMMENT ON COLUMN undecided_ag.feedbacks.content IS 'フィードバックの内容';
COMMENT ON COLUMN undecided_ag.feedbacks.rating IS '評価値';
COMMENT ON COLUMN undecided_ag.feedbacks.problem_id IS '関連する課題ID（INF-BL-12）';
COMMENT ON COLUMN undecided_ag.feedbacks.status IS '状態（ST-BL-06 新規／ST-BL-07 分類済み／ST-BL-08 対応済み）';
COMMENT ON COLUMN undecided_ag.feedbacks.submitter_employee_id IS '提出した従業員ID';
