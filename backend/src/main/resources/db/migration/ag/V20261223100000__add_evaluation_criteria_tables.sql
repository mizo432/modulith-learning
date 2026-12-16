-- 優先順位付けの評価基準（INF-PR-01）と評価項目（INF-PR-02 の name・category・weight）のテーブルを作成します（UC-PR-001、Issue #1016）。
-- 項目辞書・物理データモデルに評価基準の定義がないため、列と桁数は計画で決めています（docs/plans/issue-1016-plan.md）。
-- 評価基準はプロダクトごとに 1 つだけ定義します（UC-PR-001 前置条件）。プロダクトは別モジュール（productDiscovery）の情報のため FK を張りません。
-- 評価項目は同じモジュール・同じスキーマの evaluation_criteria を参照するため FK を張ります。
-- 重みは小数 2 桁までの 10 進数で 0 より大きく 100 以下（合計 100 はアプリで検証します、UC-PR-001 制約2）。
-- 同じ評価基準の中でカテゴリと項目名の組を一意にします（INF-PR-02 単一性）。
CREATE TABLE undecided_ag.evaluation_criteria
(
    id         BIGINT        NOT NULL PRIMARY KEY,
    product_id BIGINT        NOT NULL,
    status     VARCHAR(20)   NOT NULL CHECK (status IN ('DEFINED')),
    remarks    VARCHAR(1000),
    created_by BIGINT        NOT NULL,
    version    BIGINT        NOT NULL DEFAULT 0,
    created_at TIMESTAMP     NOT NULL,
    updated_at TIMESTAMP     NOT NULL,
    CONSTRAINT uk_evaluation_criteria_product UNIQUE (product_id)
);

COMMENT ON TABLE undecided_ag.evaluation_criteria IS '優先順位付けの評価基準（INF-PR-01）';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.id IS '評価基準の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.product_id IS '評価基準を定義したプロダクトのID（プロダクトごとに一意）';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.status IS '状態（DEFINED: 定義済み）';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.remarks IS '備考';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.created_by IS '定義者（従業員のID）';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.created_at IS '定義日時';
COMMENT ON COLUMN undecided_ag.evaluation_criteria.updated_at IS '更新日時';

CREATE TABLE undecided_ag.evaluation_criterion_items
(
    id                     BIGINT        NOT NULL PRIMARY KEY,
    evaluation_criteria_id BIGINT        NOT NULL REFERENCES undecided_ag.evaluation_criteria (id),
    category               VARCHAR(20)   NOT NULL CHECK (category IN ('VALUE', 'KANO', 'RISK', 'COST')),
    name                   VARCHAR(100)  NOT NULL,
    weight                 NUMERIC(5, 2) NOT NULL CHECK (weight > 0 AND weight <= 100),
    display_order          INTEGER       NOT NULL,
    CONSTRAINT uk_evaluation_criterion_items_category_name UNIQUE (evaluation_criteria_id, category, name)
);

COMMENT ON TABLE undecided_ag.evaluation_criterion_items IS '評価基準の評価項目（INF-PR-02）';
COMMENT ON COLUMN undecided_ag.evaluation_criterion_items.id IS '評価項目の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.evaluation_criterion_items.evaluation_criteria_id IS '評価項目が属する評価基準のID';
COMMENT ON COLUMN undecided_ag.evaluation_criterion_items.category IS '評価カテゴリ（VALUE: 価値, KANO: Kano, RISK: リスク, COST: コスト）';
COMMENT ON COLUMN undecided_ag.evaluation_criterion_items.name IS '項目名（評価基準の中でカテゴリとの組で一意）';
COMMENT ON COLUMN undecided_ag.evaluation_criterion_items.weight IS '重み（小数2桁まで、評価基準の中で合計100）';
COMMENT ON COLUMN undecided_ag.evaluation_criterion_items.display_order IS '評価基準の中での表示順（入力の順、0始まり）';
