-- 実験計画（INF-DIS-11、UC-DIS-025）テーブルを作成します。
CREATE TABLE undecided_ag.experiment_plans
(
    id            BIGINT       NOT NULL PRIMARY KEY,
    hypothesis_id BIGINT       NOT NULL,
    title         VARCHAR(200) NOT NULL,
    plan_content  TEXT         NOT NULL,
    result        TEXT,
    learning      TEXT,
    status        VARCHAR(20)  NOT NULL DEFAULT 'DRAFT'
                  CHECK (status IN ('DRAFT', 'IN_PROGRESS', 'COMPLETED')),
    created_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_experiment_plans_hypothesis FOREIGN KEY (hypothesis_id)
        REFERENCES undecided_ag.hypotheses (id) ON DELETE RESTRICT
);

CREATE INDEX idx_experiment_plans_hypothesis_id ON undecided_ag.experiment_plans (hypothesis_id);

COMMENT ON TABLE undecided_ag.experiment_plans IS '実験計画（INF-DIS-11）';
COMMENT ON COLUMN undecided_ag.experiment_plans.id IS '実験計画の一意な識別子';
COMMENT ON COLUMN undecided_ag.experiment_plans.hypothesis_id IS '関連する仮説のID';
COMMENT ON COLUMN undecided_ag.experiment_plans.title IS '実験名';
COMMENT ON COLUMN undecided_ag.experiment_plans.plan_content IS '計画内容（目的・方法・期間。UC-DIS-025 で目的が必須のため必須）';
COMMENT ON COLUMN undecided_ag.experiment_plans.result IS '実験の結果（UC-DIS-026 で記録）';
COMMENT ON COLUMN undecided_ag.experiment_plans.learning IS '実験から得られた学び（UC-DIS-026 で記録）';
COMMENT ON COLUMN undecided_ag.experiment_plans.status IS '状態（DRAFT／IN_PROGRESS／COMPLETED）';
COMMENT ON COLUMN undecided_ag.experiment_plans.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.experiment_plans.updated_at IS '更新日時';
