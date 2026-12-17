-- 要求項目のリスク評価結果（INF-PR-04）のテーブルを作成します（UC-PR-006 リスクを評価する、Issue #1021）。
-- 項目辞書・物理データモデルにリスクの定義がないため、列と桁数は計画で決めています（docs/plans/issue-1021-plan.md M4）。
-- リスクレベルは区分値のためマスタは作らず CHECK 制約で限ります（M5、ADR-003）。
-- 発生確率（0〜1）と影響度（1〜10）は任意入力のため NULL を許し、値があるときだけ範囲を CHECK 制約で限ります（M3・M4）。
-- リスク内容・備考・状態の列は持ちません（M2・M6）。優先順位スコア（priority_scores）とは別に持ち、priority_scores は変更しません（M10）。
-- 要求項目（バックログアイテム）は別モジュール（requirementBacklog）の情報のため FK を張りません。
-- 要求項目ごとに評価結果を 1 つだけ持ちます（M7）。
CREATE TABLE undecided_ag.risk_assessments
(
    id              BIGINT        NOT NULL PRIMARY KEY,
    backlog_item_id BIGINT        NOT NULL,
    risk_level      VARCHAR(20)   NOT NULL CHECK (risk_level IN ('HIGH', 'MEDIUM', 'LOW')),
    probability     NUMERIC(3, 2) CHECK (probability BETWEEN 0.00 AND 1.00),
    impact          NUMERIC(4, 2) CHECK (impact BETWEEN 1.00 AND 10.00),
    evaluated_by    BIGINT        NOT NULL,
    evaluated_at    TIMESTAMP     NOT NULL,
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL,
    CONSTRAINT uk_risk_assessments_backlog_item UNIQUE (backlog_item_id)
);

COMMENT ON TABLE undecided_ag.risk_assessments IS '要求項目のリスク評価結果（INF-PR-04）';
COMMENT ON COLUMN undecided_ag.risk_assessments.id IS 'リスク評価結果の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.risk_assessments.backlog_item_id IS '評価した要求項目（バックログアイテム）のID（要求項目ごとに一意）';
COMMENT ON COLUMN undecided_ag.risk_assessments.risk_level IS 'リスクレベル（HIGH: 高、MEDIUM: 中、LOW: 低）';
COMMENT ON COLUMN undecided_ag.risk_assessments.probability IS '発生確率（0〜1、任意）';
COMMENT ON COLUMN undecided_ag.risk_assessments.impact IS '影響度（1〜10、任意）';
COMMENT ON COLUMN undecided_ag.risk_assessments.evaluated_by IS '評価者（最後に評価した従業員のID）';
COMMENT ON COLUMN undecided_ag.risk_assessments.evaluated_at IS '評価日時（最後に評価した日時）';
COMMENT ON COLUMN undecided_ag.risk_assessments.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.risk_assessments.created_at IS '作成日時（初めて評価した日時）';
COMMENT ON COLUMN undecided_ag.risk_assessments.updated_at IS '更新日時';
