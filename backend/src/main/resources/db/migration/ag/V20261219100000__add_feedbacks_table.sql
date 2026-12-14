-- フィードバック（INF-AD-07）のテーブルを作成します（UC-AD-015、Issue #788）。
-- 物理モデルに INF-AD-07 の定義がないため、項目辞書（INF-AD-07）から列を決めています（docs/plans/issue-788-plan.md）。
-- requirementBacklog のフィードバック（feedbacks）とは別の情報のため、release_feedbacks という別のテーブルにします（F6）。
-- 1 つのリリース計画に複数のフィードバックが関連付くため（INF-AD-01 と多対1）、同じモジュール・同じスキーマの releases を参照する FK を張ります。
-- 内容は 2000 文字以内（UC-AD-015 制約2）。利用者名は必須で、桁数は EVT-AD-010 の制約に合わせます（F2）。
-- UC の「評価」は重要度として持ちます（F3）。分類・重要度は任意のカテゴリーのコード値で、値を固定する CHECK は付けません（ADR-004、F5）。
-- 状態は新規・対応中・完了・保留の 4 値で、初期状態は新規です（F4）。
-- 作成日時はサーバーが登録ごとに付けるため、同一性（利用者名・内容・作成日時）の一意制約は張りません（F8）。
-- 関連機能・対応コメントは書き込む UC がないため列を作りません（F7）。
CREATE TABLE undecided_ag.release_feedbacks
(
    id              BIGINT        NOT NULL PRIMARY KEY,
    release_plan_id BIGINT        NOT NULL REFERENCES undecided_ag.releases (id),
    user_name       VARCHAR(255)  NOT NULL,
    content         VARCHAR(2000) NOT NULL,
    category        VARCHAR(50),
    importance      VARCHAR(50),
    status          VARCHAR(20)   NOT NULL CHECK (status IN ('NEW', 'IN_PROGRESS', 'COMPLETED', 'ON_HOLD')),
    version         BIGINT        NOT NULL DEFAULT 0,
    created_at      TIMESTAMP     NOT NULL,
    updated_at      TIMESTAMP     NOT NULL
);

COMMENT ON TABLE undecided_ag.release_feedbacks IS 'フィードバック（INF-AD-07）';
COMMENT ON COLUMN undecided_ag.release_feedbacks.id IS 'フィードバックの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.release_feedbacks.release_plan_id IS '関連付けたリリース計画のID';
COMMENT ON COLUMN undecided_ag.release_feedbacks.user_name IS '利用者名';
COMMENT ON COLUMN undecided_ag.release_feedbacks.content IS 'フィードバック内容';
COMMENT ON COLUMN undecided_ag.release_feedbacks.category IS '分類（任意、カテゴリーのコード値）';
COMMENT ON COLUMN undecided_ag.release_feedbacks.importance IS '重要度（任意、カテゴリーのコード値）';
COMMENT ON COLUMN undecided_ag.release_feedbacks.status IS '状態（NEW: 新規, IN_PROGRESS: 対応中, COMPLETED: 完了, ON_HOLD: 保留）';
COMMENT ON COLUMN undecided_ag.release_feedbacks.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.release_feedbacks.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.release_feedbacks.updated_at IS '更新日時';
