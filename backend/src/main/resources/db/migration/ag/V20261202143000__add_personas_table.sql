-- ペルソナ（INF-DIS-07）テーブルを作成します。
CREATE TABLE undecided_ag.personas
(
    id            BIGINT     NOT NULL PRIMARY KEY,
    name          VARCHAR(255) NOT NULL,
    user_profile  TEXT       NOT NULL,
    needs         TEXT,
    usage_context TEXT,
    assumptions   TEXT,
    rationale     TEXT,
    created_at    TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at    TIMESTAMP  NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE undecided_ag.personas IS 'ペルソナ（INF-DIS-07）';
COMMENT ON COLUMN undecided_ag.personas.id IS 'ペルソナの一意な識別子';
COMMENT ON COLUMN undecided_ag.personas.name IS 'ペルソナの名前';
COMMENT ON COLUMN undecided_ag.personas.user_profile IS 'ユーザー像';
COMMENT ON COLUMN undecided_ag.personas.needs IS 'ユーザーのニーズ';
COMMENT ON COLUMN undecided_ag.personas.usage_context IS '利用状況';
COMMENT ON COLUMN undecided_ag.personas.assumptions IS '前提条件';
COMMENT ON COLUMN undecided_ag.personas.rationale IS 'ペルソナ作成の根拠';
COMMENT ON COLUMN undecided_ag.personas.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.personas.updated_at IS '更新日時';
