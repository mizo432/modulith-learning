-- 要求項目の優先順位スコア（INF-PR-02）のテーブルを作成します（UC-PR-004 価値を評価する、Issue #1019）。
-- 項目辞書・物理データモデルに優先順位スコアの定義がないため、列と桁数は計画で決めています（docs/plans/issue-1019-plan.md D5）。
-- 今回は価値スコアと評価の記録だけを持ち、Kano・リスク・コスト・優先順位・計算日時は UC-PR-005〜008 で列を追加します（M3）。
-- 要求項目（バックログアイテム）は別モジュール（requirementBacklog）の情報のため FK を張りません。
-- 要求項目ごとにスコアを 1 つだけ持ちます（INF-PR-02 単一性）。価値スコアは 1〜10 の整数です（UC-PR-004 制約1）。
CREATE TABLE undecided_ag.priority_scores
(
    id              BIGINT      NOT NULL PRIMARY KEY,
    backlog_item_id BIGINT      NOT NULL,
    value_score     SMALLINT    NOT NULL CHECK (value_score BETWEEN 1 AND 10),
    status          VARCHAR(20) NOT NULL CHECK (status IN ('EVALUATING')),
    evaluated_by    BIGINT      NOT NULL,
    evaluated_at    TIMESTAMP   NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    created_at      TIMESTAMP   NOT NULL,
    updated_at      TIMESTAMP   NOT NULL,
    CONSTRAINT uk_priority_scores_backlog_item UNIQUE (backlog_item_id)
);

COMMENT ON TABLE undecided_ag.priority_scores IS '要求項目の優先順位スコア（INF-PR-02）';
COMMENT ON COLUMN undecided_ag.priority_scores.id IS '優先順位スコアの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.priority_scores.backlog_item_id IS '評価した要求項目（バックログアイテム）のID（要求項目ごとに一意）';
COMMENT ON COLUMN undecided_ag.priority_scores.value_score IS '価値スコア（1〜10の整数）';
COMMENT ON COLUMN undecided_ag.priority_scores.status IS '状態（EVALUATING: 評価中）';
COMMENT ON COLUMN undecided_ag.priority_scores.evaluated_by IS '評価者（最後に評価した従業員のID）';
COMMENT ON COLUMN undecided_ag.priority_scores.evaluated_at IS '評価日時（最後に評価した日時）';
COMMENT ON COLUMN undecided_ag.priority_scores.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.priority_scores.created_at IS '作成日時（初めて評価した日時）';
COMMENT ON COLUMN undecided_ag.priority_scores.updated_at IS '更新日時';
