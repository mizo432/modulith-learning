-- バックログ項目のソース管理情報リンクテーブルを作成します（UC-BL-025、手動登録方式）。
CREATE TABLE undecided_ag.backlog_item_source_control_links (
    id BIGINT PRIMARY KEY,
    backlog_item_id BIGINT NOT NULL,
    link_type VARCHAR(32) NOT NULL,
    identifier VARCHAR(255) NOT NULL,
    url VARCHAR(2000),
    title VARCHAR(200),
    linked_by BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version_col BIGINT,
    CONSTRAINT uq_backlog_item_source_control_links_triple UNIQUE (backlog_item_id, link_type, identifier)
);

COMMENT ON TABLE undecided_ag.backlog_item_source_control_links IS 'バックログ項目のソース管理情報リンク（UC-BL-025）';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.backlog_item_id IS '関連付け先のバックログ項目ID';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.link_type IS '種別（COMMIT／BRANCH／PULL_REQUEST）';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.identifier IS '識別子（コミットハッシュ、ブランチ名、PR番号等）';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.url IS 'ソース管理システム上のURL';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.title IS '表示用タイトル';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.linked_by IS '関連付けた従業員ID';
COMMENT ON COLUMN undecided_ag.backlog_item_source_control_links.created_at IS '関連付け日時';
