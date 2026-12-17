-- 要求項目のコスト見積り（INF-PR-05）のテーブルを作成します（UC-PR-007 コストを見積もる、Issue #1022）。
-- 項目辞書・物理データモデルにコストの定義がないため、列と範囲は計画で決めています（docs/plans/issue-1022-plan.md M4）。
-- 実装コストは必須、維持コストは任意入力のため NULL を許し、どちらも 1 以上の整数に CHECK 制約で限ります（M3・M4）。
-- コストの単位（人日・ストーリーポイント）は区分値のためマスタは作らず CHECK 制約で限ります（M5、ADR-003）。
-- 備考・状態の列は持ちません（M6・M7）。優先順位スコア（priority_scores）とは別に持ち、priority_scores は変更しません（M9）。
-- 要求項目（バックログアイテム）は別モジュール（requirementBacklog）の情報のため FK を張りません。
-- 要求項目ごとに見積りを 1 つだけ持ちます（M10）。
CREATE TABLE undecided_ag.cost_estimates
(
    id                  BIGINT      NOT NULL PRIMARY KEY,
    backlog_item_id     BIGINT      NOT NULL,
    implementation_cost INTEGER     NOT NULL CHECK (implementation_cost >= 1),
    maintenance_cost    INTEGER     CHECK (maintenance_cost >= 1),
    cost_unit           VARCHAR(20) NOT NULL CHECK (cost_unit IN ('PERSON_DAY', 'STORY_POINT')),
    estimated_by        BIGINT      NOT NULL,
    estimated_at        TIMESTAMP   NOT NULL,
    version             BIGINT      NOT NULL DEFAULT 0,
    created_at          TIMESTAMP   NOT NULL,
    updated_at          TIMESTAMP   NOT NULL,
    CONSTRAINT uk_cost_estimates_backlog_item UNIQUE (backlog_item_id)
);

COMMENT ON TABLE undecided_ag.cost_estimates IS '要求項目のコスト見積り（INF-PR-05）';
COMMENT ON COLUMN undecided_ag.cost_estimates.id IS 'コスト見積りの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.cost_estimates.backlog_item_id IS '見積もった要求項目（バックログアイテム）のID（要求項目ごとに一意）';
COMMENT ON COLUMN undecided_ag.cost_estimates.implementation_cost IS '実装コスト（1以上の整数）';
COMMENT ON COLUMN undecided_ag.cost_estimates.maintenance_cost IS '維持コスト（1以上の整数、任意）';
COMMENT ON COLUMN undecided_ag.cost_estimates.cost_unit IS 'コストの単位（PERSON_DAY: 人日、STORY_POINT: ストーリーポイント）';
COMMENT ON COLUMN undecided_ag.cost_estimates.estimated_by IS '見積もり者（最後に見積もった従業員のID）';
COMMENT ON COLUMN undecided_ag.cost_estimates.estimated_at IS '見積もり日時（最後に見積もった日時）';
COMMENT ON COLUMN undecided_ag.cost_estimates.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.cost_estimates.created_at IS '作成日時（初めて見積もった日時）';
COMMENT ON COLUMN undecided_ag.cost_estimates.updated_at IS '更新日時';
