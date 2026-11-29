-- 未決定事項テーブルを作成します（INF-BL-25 未決定一覧）。
CREATE TABLE undecided_ag.undecided_items (
    id BIGINT PRIMARY KEY,
    scrum_team_id BIGINT NOT NULL,
    title VARCHAR(200) NOT NULL,
    category VARCHAR(20) NOT NULL,
    details TEXT,
    status VARCHAR(20) NOT NULL,
    decision_content TEXT,
    rejection_reason TEXT,
    creator_employee_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.undecided_items IS '未決定事項';
COMMENT ON COLUMN undecided_ag.undecided_items.scrum_team_id IS '所属するスクラムチームID';
COMMENT ON COLUMN undecided_ag.undecided_items.title IS 'タイトル';
COMMENT ON COLUMN undecided_ag.undecided_items.category IS 'カテゴリ（FUNCTION/DESIGN/IMPLEMENTATION/TEST/OTHER）';
COMMENT ON COLUMN undecided_ag.undecided_items.details IS '詳細';
COMMENT ON COLUMN undecided_ag.undecided_items.status IS '状態（UNDECIDED/DECIDED/REJECTED）';
COMMENT ON COLUMN undecided_ag.undecided_items.decision_content IS '決定内容';
COMMENT ON COLUMN undecided_ag.undecided_items.rejection_reason IS '却下理由';
COMMENT ON COLUMN undecided_ag.undecided_items.creator_employee_id IS '登録した従業員ID';
