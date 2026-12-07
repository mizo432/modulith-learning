-- Product Goal（INF-DIS-02）テーブルを作成します。
CREATE TABLE undecided_ag.product_goals
(
    id                BIGINT      NOT NULL PRIMARY KEY,
    product_vision_id BIGINT      NOT NULL,
    title             TEXT        NOT NULL,
    description       TEXT        NOT NULL,
    start_date        DATE        NOT NULL,
    end_date          DATE        NOT NULL,
    status            VARCHAR(20) NOT NULL,
    created_at        TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at        TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_product_goals_product_vision FOREIGN KEY (product_vision_id)
        REFERENCES undecided_ag.product_visions (id) ON DELETE RESTRICT,
    CONSTRAINT ck_product_goals_period CHECK (start_date <= end_date),
    CONSTRAINT ck_product_goals_status CHECK (status IN ('NOT_SET', 'IN_PROGRESS', 'ACHIEVED', 'CANCELLED'))
);

CREATE INDEX idx_product_goals_product_vision_id ON undecided_ag.product_goals (product_vision_id);

COMMENT ON TABLE undecided_ag.product_goals IS 'Product Goal（INF-DIS-02）';
COMMENT ON COLUMN undecided_ag.product_goals.id IS 'Product Goalの一意な識別子';
COMMENT ON COLUMN undecided_ag.product_goals.product_vision_id IS '所属するProduct VisionのID';
COMMENT ON COLUMN undecided_ag.product_goals.title IS '目標名';
COMMENT ON COLUMN undecided_ag.product_goals.description IS '目標説明';
COMMENT ON COLUMN undecided_ag.product_goals.start_date IS '開始日';
COMMENT ON COLUMN undecided_ag.product_goals.end_date IS '終了日';
COMMENT ON COLUMN undecided_ag.product_goals.status IS '状態（NOT_SET／IN_PROGRESS／ACHIEVED／CANCELLED）';
COMMENT ON COLUMN undecided_ag.product_goals.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.product_goals.updated_at IS '更新日時';
