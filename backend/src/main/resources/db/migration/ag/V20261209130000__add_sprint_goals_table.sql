-- Sprint Goal（INF-SP-02）テーブルを作成します（UC-SP-004、Issue #1064）。
-- スプリント（INF-SP-01）と 1 対 1。sprints テーブルはスキーマ未指定で作成されているため FK は張らず、
-- sprint_id の一意制約で 1 対 1 を担保します。
CREATE TABLE undecided_ag.sprint_goals
(
    id               BIGINT        NOT NULL PRIMARY KEY,
    sprint_id        BIGINT        NOT NULL,
    goal_description VARCHAR(500)  NOT NULL,
    related_items    VARCHAR(2000),
    version          BIGINT        NOT NULL DEFAULT 0,
    created_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at       TIMESTAMP     NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at       TIMESTAMP,
    CONSTRAINT uk_sprint_goals_sprint UNIQUE (sprint_id)
);

COMMENT ON TABLE undecided_ag.sprint_goals IS 'Sprint Goal（INF-SP-02）';
COMMENT ON COLUMN undecided_ag.sprint_goals.id IS 'Sprint Goalの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_goals.sprint_id IS '対象スプリントのID';
COMMENT ON COLUMN undecided_ag.sprint_goals.goal_description IS 'スプリントの目的（500文字以内）';
COMMENT ON COLUMN undecided_ag.sprint_goals.related_items IS '関連項目';
COMMENT ON COLUMN undecided_ag.sprint_goals.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.sprint_goals.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_goals.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.sprint_goals.deleted_at IS '論理削除日時。nullの場合は未削除';
