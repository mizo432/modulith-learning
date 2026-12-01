-- バックログ階層テーブルを作成します（INF-BL-06 バックログ階層、UC-BL-011）。
-- 子は親を1つだけ持つため、child_item_id に一意制約を付けます。
CREATE TABLE undecided_ag.backlog_hierarchies (
    id BIGINT PRIMARY KEY,
    parent_item_id BIGINT NOT NULL,
    child_item_id BIGINT NOT NULL,
    level INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    version_col BIGINT,
    CONSTRAINT uq_backlog_hierarchies_child UNIQUE (child_item_id)
);

COMMENT ON TABLE undecided_ag.backlog_hierarchies IS 'バックログ階層';
COMMENT ON COLUMN undecided_ag.backlog_hierarchies.parent_item_id IS '親項目の識別子';
COMMENT ON COLUMN undecided_ag.backlog_hierarchies.child_item_id IS '子項目の識別子';
COMMENT ON COLUMN undecided_ag.backlog_hierarchies.level IS '階層レベル（子の深さ。ルートの項目を1とする）';
