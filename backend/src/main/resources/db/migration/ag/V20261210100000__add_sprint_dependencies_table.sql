-- 依存関係（INF-SP-05）のテーブルを作成します（UC-SP-012、Issue #1070）。
-- 依存元・依存先は同一モジュール・同一スキーマの Sprint Backlog項目（sprint_backlog_items）を参照します。
CREATE TABLE undecided_ag.sprint_dependencies
(
    id              BIGINT        NOT NULL PRIMARY KEY,
    source_item_id  BIGINT        NOT NULL REFERENCES undecided_ag.sprint_backlog_items (id),
    target_item_id  BIGINT        NOT NULL REFERENCES undecided_ag.sprint_backlog_items (id),
    dependency_type VARCHAR(20)   NOT NULL CHECK (dependency_type IN ('BLOCKS', 'REQUIRES', 'RELATES_TO')),
    description     VARCHAR(1000),
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at      TIMESTAMP,
    CONSTRAINT uq_sprint_dependencies_pair UNIQUE (source_item_id, target_item_id)
);

CREATE INDEX idx_sprint_dependencies_source_id ON undecided_ag.sprint_dependencies (source_item_id);
CREATE INDEX idx_sprint_dependencies_target_id ON undecided_ag.sprint_dependencies (target_item_id);

COMMENT ON TABLE undecided_ag.sprint_dependencies IS '依存関係（INF-SP-05）';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.id IS '依存関係の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.source_item_id IS '依存元のSprint Backlog項目ID';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.target_item_id IS '依存先のSprint Backlog項目ID';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.dependency_type IS '依存関係の種類（BLOCKS: 依存元が先行, REQUIRES: 依存先が先行, RELATES_TO: 順序なし）';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.description IS '依存関係の説明（1000文字以内）';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.sprint_dependencies.deleted_at IS '論理削除日時。nullの場合は未削除';
