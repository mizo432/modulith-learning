-- Product Vision（INF-DIS-01）テーブルを作成します。
CREATE TABLE undecided_ag.product_visions
(
    id            BIGINT      NOT NULL PRIMARY KEY,
    target_users  TEXT        NOT NULL,
    problem       TEXT        NOT NULL,
    future_vision TEXT        NOT NULL,
    status        VARCHAR(20) NOT NULL,
    created_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE undecided_ag.product_visions IS 'Product Vision（INF-DIS-01）';
COMMENT ON COLUMN undecided_ag.product_visions.id IS 'Product Visionの一意な識別子';
COMMENT ON COLUMN undecided_ag.product_visions.target_users IS '対象者';
COMMENT ON COLUMN undecided_ag.product_visions.problem IS '課題';
COMMENT ON COLUMN undecided_ag.product_visions.future_vision IS '目指す将来像';
COMMENT ON COLUMN undecided_ag.product_visions.status IS '状態（DRAFT／PUBLISHED／UPDATING）';
COMMENT ON COLUMN undecided_ag.product_visions.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.product_visions.updated_at IS '更新日時';
