-- デイリースクラムの記録のテーブルを作成します（UC-SP-016、Issue #1074）。
-- 構造は詳細設計「20. daily_scrums」に従い、UC-SP-016 基本フロー 3 の入力項目（状況・計画調整）の列と version 列を追加します。
-- sprints・チームメンバーは FK を張らず ID 参照とします（AGENTS.md「DB の FK 制約もモジュール内に閉じる」、#1067 と同じ扱い）。
-- 自由記述の列は TEXT とし、最大文字数はアプリ側（DailyScrum の定数）で検証します。
CREATE TABLE undecided_ag.daily_scrums
(
    id              BIGINT    NOT NULL PRIMARY KEY,
    sprint_id       BIGINT    NOT NULL,
    team_member_id  BIGINT    NOT NULL,
    scrum_date      DATE      NOT NULL,
    yesterday_work  TEXT,
    today_work      TEXT,
    blockers        TEXT,
    goal_status     TEXT      NOT NULL,
    plan_adjustment TEXT,
    version         BIGINT    NOT NULL DEFAULT 0,
    created_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at      TIMESTAMP
);

CREATE INDEX idx_daily_scrums_sprint_id ON undecided_ag.daily_scrums (sprint_id);
CREATE INDEX idx_daily_scrums_scrum_date ON undecided_ag.daily_scrums (scrum_date);
-- 同じスプリントの同じ日付の記録は 1 回のみ（EVT-SP-013 制約2）。論理削除済みの記録は対象外
CREATE UNIQUE INDEX uk_daily_scrums_sprint_date
    ON undecided_ag.daily_scrums (sprint_id, scrum_date)
    WHERE deleted_at IS NULL;

COMMENT ON TABLE undecided_ag.daily_scrums IS 'デイリースクラムの記録';
COMMENT ON COLUMN undecided_ag.daily_scrums.id IS 'デイリースクラムの記録の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.daily_scrums.sprint_id IS '対象スプリントのID';
COMMENT ON COLUMN undecided_ag.daily_scrums.team_member_id IS '記録した開発チームメンバーの従業員ID';
COMMENT ON COLUMN undecided_ag.daily_scrums.scrum_date IS 'デイリースクラムの実施日（記録した日）';
COMMENT ON COLUMN undecided_ag.daily_scrums.yesterday_work IS '昨日の作業（2000文字以内）';
COMMENT ON COLUMN undecided_ag.daily_scrums.today_work IS '今日の予定（2000文字以内）';
COMMENT ON COLUMN undecided_ag.daily_scrums.blockers IS '障害（1000文字以内）';
COMMENT ON COLUMN undecided_ag.daily_scrums.goal_status IS 'Sprint Goal に向けた状況（必須、1000文字以内）';
COMMENT ON COLUMN undecided_ag.daily_scrums.plan_adjustment IS '計画調整（1000文字以内）';
COMMENT ON COLUMN undecided_ag.daily_scrums.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.daily_scrums.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.daily_scrums.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.daily_scrums.deleted_at IS '論理削除日時。nullの場合は未削除';
