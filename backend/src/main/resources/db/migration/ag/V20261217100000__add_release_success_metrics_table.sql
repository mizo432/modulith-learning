-- リリースの成功指標（INF-AD-05）のテーブルを作成します（UC-AD-010、Issue #783）。
-- 物理モデルに INF-AD-05 の定義がないため、項目辞書（INF-AD-05）から列を決めています（docs/plans/issue-783-plan.md）。
-- AG-01 の成功指標（success_metrics、INF-DIS-09）とは別の情報のため、別のテーブルにします。
-- 1 つのリリース計画に複数の成功指標が関連付くため（INF-AD-01 と多対1）、指標名の一意性は計画ごとにします（R6）。
-- 同じモジュール・同じスキーマの releases を参照するため FK を張ります。
-- 目標値は正の整数（UC-AD-010 制約2、R1）。測定頻度はカテゴリーのコード値のため CHECK 制約を付けません（ADR-004、R5）。
-- 指標名・測定方法・単位の桁数は EVT-AD-007 の制約に合わせます（R4）。作成者は従業員の Snowflake ID で持ちます（R10）。
CREATE TABLE undecided_ag.release_success_metrics
(
    id                    BIGINT       NOT NULL PRIMARY KEY,
    release_plan_id       BIGINT       NOT NULL REFERENCES undecided_ag.releases (id),
    name                  VARCHAR(255) NOT NULL,
    target_value          BIGINT       NOT NULL CHECK (target_value > 0),
    measurement_method    VARCHAR(500) NOT NULL,
    measurement_frequency VARCHAR(50)  NOT NULL,
    unit                  VARCHAR(100) NOT NULL,
    status                VARCHAR(20)  NOT NULL CHECK (status IN ('DEFINED', 'MEASURING', 'ACHIEVED', 'NOT_ACHIEVED')),
    created_by            BIGINT       NOT NULL,
    version               BIGINT       NOT NULL DEFAULT 0,
    created_at            TIMESTAMP    NOT NULL,
    updated_at            TIMESTAMP    NOT NULL,
    CONSTRAINT uk_release_success_metrics_plan_name UNIQUE (release_plan_id, name)
);

COMMENT ON TABLE undecided_ag.release_success_metrics IS 'リリースの成功指標（INF-AD-05）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.id IS '成功指標の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.release_plan_id IS '関連付けたリリース計画のID';
COMMENT ON COLUMN undecided_ag.release_success_metrics.name IS '指標名（計画の中で一意）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.target_value IS '目標値（正の整数）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.measurement_method IS '測定方法';
COMMENT ON COLUMN undecided_ag.release_success_metrics.measurement_frequency IS '測定頻度（カテゴリーのコード値）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.unit IS '単位';
COMMENT ON COLUMN undecided_ag.release_success_metrics.status IS '状態（DEFINED: 定義済, MEASURING: 測定中, ACHIEVED: 達成, NOT_ACHIEVED: 未達成）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.created_by IS '作成者（従業員のID）';
COMMENT ON COLUMN undecided_ag.release_success_metrics.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.release_success_metrics.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.release_success_metrics.updated_at IS '更新日時';
