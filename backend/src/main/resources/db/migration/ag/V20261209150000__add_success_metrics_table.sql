-- 成功指標（INF-DIS-09、UC-DIS-020）テーブルを作成します。
-- definition は UC-DIS-020 の制約 1（定義は必須）に従い、物理データモデルに追加した列です。
CREATE TABLE undecided_ag.success_metrics
(
    id               BIGINT        NOT NULL PRIMARY KEY,
    product_goal_id  BIGINT        NOT NULL,
    name             VARCHAR(100)  NOT NULL,
    definition       TEXT          NOT NULL,
    unit             VARCHAR(20),
    baseline         NUMERIC(20, 4),
    target_value     NUMERIC(20, 4),
    data_source      VARCHAR(200),
    update_frequency VARCHAR(50),
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_success_metrics_product_goal FOREIGN KEY (product_goal_id)
        REFERENCES undecided_ag.product_goals (id) ON DELETE RESTRICT
);

CREATE INDEX idx_success_metrics_product_goal_id ON undecided_ag.success_metrics (product_goal_id);

COMMENT ON TABLE undecided_ag.success_metrics IS '成功指標（INF-DIS-09）';
COMMENT ON COLUMN undecided_ag.success_metrics.id IS '成功指標の一意な識別子';
COMMENT ON COLUMN undecided_ag.success_metrics.product_goal_id IS '所属するProduct GoalのID';
COMMENT ON COLUMN undecided_ag.success_metrics.name IS '指標名';
COMMENT ON COLUMN undecided_ag.success_metrics.definition IS '指標の定義';
COMMENT ON COLUMN undecided_ag.success_metrics.unit IS '単位';
COMMENT ON COLUMN undecided_ag.success_metrics.baseline IS '基準値';
COMMENT ON COLUMN undecided_ag.success_metrics.target_value IS '目標値';
COMMENT ON COLUMN undecided_ag.success_metrics.data_source IS 'データ元';
COMMENT ON COLUMN undecided_ag.success_metrics.update_frequency IS '更新頻度（カテゴリーコード）';
COMMENT ON COLUMN undecided_ag.success_metrics.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.success_metrics.updated_at IS '更新日時';
