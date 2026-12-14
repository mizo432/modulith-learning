-- 利用状況（INF-AD-04）のテーブルを作成します（UC-AD-009、Issue #782）。
-- 物理モデルに usages の定義がないため、項目辞書（INF-AD-04）から列を決めています（docs/plans/issue-782-plan.md）。
-- 1 つの機能の 1 測定期間に対する利用状況は 1 つのため（INF-AD-04 の単一性・同一性）、機能名＋測定期間に一意制約を張ります。
-- 機能名・アクセス傾向の桁数は EVT-AD-006 の制約（255 文字・100 文字）に合わせます（W4）。
-- プロダクト・リリース計画との関連はないため（INF-AD-04 の関連情報は INF-AD-05 だけ）、FK は張りません。
CREATE TABLE undecided_ag.usages
(
    id                    BIGINT           NOT NULL PRIMARY KEY,
    feature_name          VARCHAR(255)     NOT NULL,
    period_start          DATE             NOT NULL,
    period_end            DATE             NOT NULL,
    usage_count           INTEGER,
    active_user_count     INTEGER,
    access_trend          VARCHAR(100),
    average_usage_minutes DOUBLE PRECISION,
    status                VARCHAR(20)      NOT NULL CHECK (status IN ('MEASURING', 'COMPLETED')),
    version               BIGINT           NOT NULL DEFAULT 0,
    created_at            TIMESTAMP        NOT NULL,
    updated_at            TIMESTAMP,
    CONSTRAINT uk_usages_feature_period UNIQUE (feature_name, period_start, period_end)
);

COMMENT ON TABLE undecided_ag.usages IS '利用状況（INF-AD-04）';
COMMENT ON COLUMN undecided_ag.usages.id IS '利用状況の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.usages.feature_name IS '利用状況の対象となる機能名';
COMMENT ON COLUMN undecided_ag.usages.period_start IS '測定期間の開始日';
COMMENT ON COLUMN undecided_ag.usages.period_end IS '測定期間の終了日';
COMMENT ON COLUMN undecided_ag.usages.usage_count IS '利用頻度（機能の利用回数、任意）';
COMMENT ON COLUMN undecided_ag.usages.active_user_count IS 'アクティブユーザー数（任意）';
COMMENT ON COLUMN undecided_ag.usages.access_trend IS 'アクセス傾向（任意）';
COMMENT ON COLUMN undecided_ag.usages.average_usage_minutes IS '平均利用時間（分、任意）';
COMMENT ON COLUMN undecided_ag.usages.status IS '状態（MEASURING: 測定中, COMPLETED: 完了）';
COMMENT ON COLUMN undecided_ag.usages.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.usages.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.usages.updated_at IS '更新日時（測定中は未設定）';
