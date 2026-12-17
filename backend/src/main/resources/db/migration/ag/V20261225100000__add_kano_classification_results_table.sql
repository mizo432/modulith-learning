-- 要求項目の Kano 分類結果（INF-PR-03）のテーブルを作成します（UC-PR-005 Kano分類を行う、Issue #1020）。
-- 項目辞書・物理データモデルに AG-03 の定義がないため、列と桁数は計画で決めています（docs/plans/issue-1020-plan.md D5・D6）。
-- Kano カテゴリのコード値と桁数は項目辞書 2.8 の Kano 分類に合わせます（M4）。区分値のためマスタは作らず CHECK 制約で限ります（M5、ADR-003）。
-- 優先順位スコア（priority_scores）とは別に持ち、priority_scores は変更しません（M3）。状態の列は持ちません（M6）。
-- 要求項目（バックログアイテム）は別モジュール（requirementBacklog）の情報のため FK を張りません。
-- 要求項目ごとに分類結果を 1 つだけ持ちます（INF-PR-03 単一性、BR-PR-03）。
CREATE TABLE undecided_ag.kano_classification_results
(
    id              BIGINT      NOT NULL PRIMARY KEY,
    backlog_item_id BIGINT      NOT NULL,
    kano_category   VARCHAR(20) NOT NULL CHECK (kano_category IN ('MUST_BE', 'ONE_DIMENSIONAL', 'ATTRACTIVE', 'INDIFFERENT', 'REVERSE')),
    evaluated_by    BIGINT      NOT NULL,
    evaluated_at    TIMESTAMP   NOT NULL,
    version         BIGINT      NOT NULL DEFAULT 0,
    created_at      TIMESTAMP   NOT NULL,
    updated_at      TIMESTAMP   NOT NULL,
    CONSTRAINT uk_kano_classification_results_backlog_item UNIQUE (backlog_item_id)
);

COMMENT ON TABLE undecided_ag.kano_classification_results IS '要求項目のKano分類結果（INF-PR-03）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.id IS 'Kano分類結果の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.backlog_item_id IS '分類した要求項目（バックログアイテム）のID（要求項目ごとに一意）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.kano_category IS 'Kanoカテゴリ（MUST_BE: 当たり前品質、ONE_DIMENSIONAL: 一元品質、ATTRACTIVE: 魅力的品質、INDIFFERENT: 無関心品質、REVERSE: 逆品質）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.evaluated_by IS '評価者（最後に分類した従業員のID）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.evaluated_at IS '評価日時（最後に分類した日時）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.kano_classification_results.created_at IS '作成日時（初めて分類した日時）';
COMMENT ON COLUMN undecided_ag.kano_classification_results.updated_at IS '更新日時';
