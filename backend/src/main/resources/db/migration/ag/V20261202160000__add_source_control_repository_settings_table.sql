-- スクラムチーム単位のソース管理リポジトリ設定テーブルを作成します（UC-BL-025、ES-03自動取得、Issue #1131）。
-- アクセストークンはアプリケーション側で暗号化して保存します。
CREATE TABLE undecided_ag.source_control_repository_settings (
    id BIGINT PRIMARY KEY,
    scrum_team_id BIGINT NOT NULL,
    owner VARCHAR(100) NOT NULL,
    repository VARCHAR(100) NOT NULL,
    access_token TEXT,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version_col BIGINT,
    CONSTRAINT uq_source_control_repository_settings_team UNIQUE (scrum_team_id)
);

COMMENT ON TABLE undecided_ag.source_control_repository_settings IS 'ソース管理リポジトリ設定（UC-BL-025、チーム単位）';
COMMENT ON COLUMN undecided_ag.source_control_repository_settings.scrum_team_id IS '対象のスクラムチームID';
COMMENT ON COLUMN undecided_ag.source_control_repository_settings.owner IS 'リポジトリのオーナー';
COMMENT ON COLUMN undecided_ag.source_control_repository_settings.repository IS 'リポジトリ名';
COMMENT ON COLUMN undecided_ag.source_control_repository_settings.access_token IS 'アクセストークン（暗号化して保存）';
COMMENT ON COLUMN undecided_ag.source_control_repository_settings.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.source_control_repository_settings.updated_at IS '最終更新日時';
