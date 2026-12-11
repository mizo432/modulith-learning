-- Sprint Backlog項目（INF-SP-03）に関連付けたソース管理情報のテーブルを作成します（UC-SP-018、Issue #1075）。
-- 関連付け先は同一モジュール・同一スキーマの Sprint Backlog項目（sprint_backlog_items）を参照します。
-- 種別・識別子・タイトル・URL は ES-03（ソース管理システム）から取得した候補の値を保存します。
CREATE TABLE undecided_ag.sprint_backlog_item_source_control_links
(
    id                     BIGINT        NOT NULL PRIMARY KEY,
    sprint_backlog_item_id BIGINT        NOT NULL REFERENCES undecided_ag.sprint_backlog_items (id),
    link_type              VARCHAR(20)   NOT NULL CHECK (link_type IN ('COMMIT', 'BRANCH', 'PULL_REQUEST')),
    identifier             VARCHAR(255)  NOT NULL,
    title                  VARCHAR(200),
    url                    VARCHAR(2000),
    linked_by              BIGINT        NOT NULL,
    version                BIGINT        NOT NULL DEFAULT 0,
    created_at             TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at             TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT uq_sprint_backlog_item_source_control_links
        UNIQUE (sprint_backlog_item_id, link_type, identifier)
);

CREATE INDEX idx_sprint_backlog_item_source_control_links_item_id
    ON undecided_ag.sprint_backlog_item_source_control_links (sprint_backlog_item_id);

COMMENT ON TABLE undecided_ag.sprint_backlog_item_source_control_links IS 'Sprint Backlog項目のソース管理情報の関連付け（UC-SP-018）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.id IS '関連付けの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.sprint_backlog_item_id IS '関連付け先のSprint Backlog項目ID';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.link_type IS 'ソース管理情報の種別（COMMIT: コミット, BRANCH: ブランチ, PULL_REQUEST: プルリクエスト）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.identifier IS '識別子（コミットSHA、ブランチ名、PR番号。255文字以内）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.title IS 'ES-03から取得した表示用タイトル（200文字以内）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.url IS 'ES-03上のURL（2000文字以内。ブランチの場合はnull）';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.linked_by IS '関連付けた従業員のID';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_backlog_item_source_control_links.updated_at IS '更新日時';
