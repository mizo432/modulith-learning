-- Sprint Review（INF-SR-01）のテーブルを作成します（UC-SR-001、Issue #1082）。
-- 物理モデル（docs/23 詳細設計書 21. sprint_reviews）に、UC-SR-001 の後置条件に必要な状態列（INF-SR-11）と、
-- 楽観ロック用の version 列を加えています。
-- 対象 Sprint（sprints）はスキーマが異なる他モジュールの管理対象のため、FK は張らず ID 参照とします。
-- 1 Sprint に 1 Review（INF-SR-01 の単一性、UC-SR-001 制約2）は一意制約で担保します。
CREATE TABLE undecided_ag.sprint_reviews
(
    id          BIGINT      NOT NULL PRIMARY KEY,
    sprint_id   BIGINT      NOT NULL,
    review_date DATE        NOT NULL,
    status      VARCHAR(20) NOT NULL CHECK (status IN ('NOT_PREPARED', 'PREPARING', 'PREPARED', 'IN_PROGRESS', 'COMPLETED')),
    summary     TEXT,
    feedback    TEXT,
    attendees   TEXT,
    version     BIGINT      NOT NULL DEFAULT 0,
    created_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at  TIMESTAMP,
    CONSTRAINT uk_sprint_reviews_sprint UNIQUE (sprint_id)
);

COMMENT ON TABLE undecided_ag.sprint_reviews IS 'Sprint Review（INF-SR-01）';
COMMENT ON COLUMN undecided_ag.sprint_reviews.id IS 'Sprint Reviewの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_reviews.sprint_id IS '対象SprintのID（1 Sprintに1 Review）';
COMMENT ON COLUMN undecided_ag.sprint_reviews.review_date IS 'レビュー日付（開催日）';
COMMENT ON COLUMN undecided_ag.sprint_reviews.status IS '状態（NOT_PREPARED: 未準備, PREPARING: 準備中, PREPARED: 準備完了, IN_PROGRESS: 開催中, COMPLETED: 完了）';
COMMENT ON COLUMN undecided_ag.sprint_reviews.summary IS '要約';
COMMENT ON COLUMN undecided_ag.sprint_reviews.feedback IS 'フィードバック';
COMMENT ON COLUMN undecided_ag.sprint_reviews.attendees IS '参加者リスト（JSON）';
COMMENT ON COLUMN undecided_ag.sprint_reviews.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.sprint_reviews.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_reviews.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.sprint_reviews.deleted_at IS '論理削除日時。nullの場合は未削除';
