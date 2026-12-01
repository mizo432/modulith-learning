-- バックログアイテム間の関連付けテーブルを作成します（UC-BL-021、INF-BL-07）。
CREATE TABLE undecided_ag.backlog_item_relations (
    id BIGINT PRIMARY KEY,
    source_item_id BIGINT NOT NULL,
    target_item_id BIGINT NOT NULL,
    relation_type VARCHAR(32) NOT NULL,
    description TEXT,
    created_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    version_col BIGINT,
    CONSTRAINT uq_backlog_item_relations_triple UNIQUE (source_item_id, target_item_id, relation_type)
);

COMMENT ON TABLE undecided_ag.backlog_item_relations IS 'バックログアイテム間の関連付け（INF-BL-07）';
COMMENT ON COLUMN undecided_ag.backlog_item_relations.source_item_id IS '関連元のバックログアイテムID';
COMMENT ON COLUMN undecided_ag.backlog_item_relations.target_item_id IS '関連先のバックログアイテムID';
COMMENT ON COLUMN undecided_ag.backlog_item_relations.relation_type IS '関連種別（SIMILAR／REFERENCE／DEPENDENCY）';
COMMENT ON COLUMN undecided_ag.backlog_item_relations.description IS '関連の説明';
COMMENT ON COLUMN undecided_ag.backlog_item_relations.created_by IS '関連を設定した従業員ID';
COMMENT ON COLUMN undecided_ag.backlog_item_relations.created_at IS '設定日時';
