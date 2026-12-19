-- 優先順位スコア（INF-PR-02）に優先順位の計算結果の列を加えます（UC-PR-008 優先順位を計算する、Issue #1023）。
-- 項目辞書・物理データモデルに優先順位スコアの定義がないため、列と範囲は計画で決めています（docs/plans/issue-1023-plan.md D7・M7）。
-- 計算スコアは 0〜100（BR-PR-02）の小数 2 桁、優先順位（INF-PR-02 #7）は 1 からの整数です。
-- 計算前の行が残るため 4 列とも NULL を許し、4 列すべて NULL か、すべて値ありかを CHECK 制約で保証します。
-- 計算者は別モジュールの従業員のため FK を張りません。
-- 状態に未決定（UNDECIDED）を加えるため、作成時に名前を付けずに作った状態の CHECK 制約（PostgreSQL が付けた名前
-- priority_scores_status_check）を作り直します（M5、ADR-003）。
ALTER TABLE undecided_ag.priority_scores
    DROP CONSTRAINT priority_scores_status_check;

ALTER TABLE undecided_ag.priority_scores
    ADD CONSTRAINT ck_priority_scores_status CHECK (status IN ('EVALUATING', 'UNDECIDED'));

ALTER TABLE undecided_ag.priority_scores
    ADD COLUMN calculated_score NUMERIC(5, 2),
    ADD COLUMN priority         INTEGER,
    ADD COLUMN calculated_by    BIGINT,
    ADD COLUMN calculated_at    TIMESTAMP,
    ADD CONSTRAINT ck_priority_scores_calculated_score CHECK (calculated_score >= 0 AND calculated_score <= 100),
    ADD CONSTRAINT ck_priority_scores_priority CHECK (priority >= 1),
    ADD CONSTRAINT ck_priority_scores_calculation CHECK (
        (calculated_score IS NULL AND priority IS NULL AND calculated_by IS NULL AND calculated_at IS NULL)
        OR (calculated_score IS NOT NULL AND priority IS NOT NULL AND calculated_by IS NOT NULL AND calculated_at IS NOT NULL)
    );

COMMENT ON COLUMN undecided_ag.priority_scores.status IS '状態（EVALUATING: 評価中、UNDECIDED: 未決定）';
COMMENT ON COLUMN undecided_ag.priority_scores.calculated_score IS '計算スコア（0〜100、小数2桁。計算前はNULL）';
COMMENT ON COLUMN undecided_ag.priority_scores.priority IS '優先順位（1から。同点は同じ順位。計算前はNULL）';
COMMENT ON COLUMN undecided_ag.priority_scores.calculated_by IS '計算者（最後に計算した従業員のID。計算前はNULL）';
COMMENT ON COLUMN undecided_ag.priority_scores.calculated_at IS '計算日時（最後に計算した日時。計算前はNULL）';
