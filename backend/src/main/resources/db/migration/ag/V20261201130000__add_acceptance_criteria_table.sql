-- 受入条件テーブルを作成します（INF-BL-02 受入条件、UC-BL-015）。
CREATE TABLE undecided_ag.acceptance_criteria (
    id BIGINT PRIMARY KEY,
    backlog_item_id BIGINT NOT NULL,
    condition_name VARCHAR(500) NOT NULL,
    description TEXT NOT NULL,
    scenario TEXT,
    expected_result TEXT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.acceptance_criteria IS '受入条件';
COMMENT ON COLUMN undecided_ag.acceptance_criteria.backlog_item_id IS '関連するバックログ項目ID（INF-BL-01）';
COMMENT ON COLUMN undecided_ag.acceptance_criteria.condition_name IS '条件の名前';
COMMENT ON COLUMN undecided_ag.acceptance_criteria.description IS '条件の詳細説明';
COMMENT ON COLUMN undecided_ag.acceptance_criteria.scenario IS 'テストシナリオ';
COMMENT ON COLUMN undecided_ag.acceptance_criteria.expected_result IS '期待される結果';
