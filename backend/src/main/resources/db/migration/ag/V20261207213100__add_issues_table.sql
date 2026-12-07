-- 課題（INF-DIS-03、UC-DIS-007）テーブルを作成します。
CREATE TABLE undecided_ag.issues
(
    id         BIGINT       NOT NULL PRIMARY KEY,
    title      VARCHAR(200) NOT NULL,
    background TEXT,
    impact     TEXT,
    reporter   VARCHAR(100),
    status     VARCHAR(20)  NOT NULL DEFAULT 'NEW'
               CHECK (status IN ('NEW', 'INVESTIGATING', 'RESOLVED', 'ON_HOLD')),
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE undecided_ag.issues IS '課題（INF-DIS-03）';
COMMENT ON COLUMN undecided_ag.issues.id IS '課題の一意な識別子';
COMMENT ON COLUMN undecided_ag.issues.title IS '課題名';
COMMENT ON COLUMN undecided_ag.issues.background IS '背景';
COMMENT ON COLUMN undecided_ag.issues.impact IS '影響';
COMMENT ON COLUMN undecided_ag.issues.reporter IS '報告者（氏名の自由記述）';
COMMENT ON COLUMN undecided_ag.issues.status IS '状態（NEW／INVESTIGATING／RESOLVED／ON_HOLD）';
COMMENT ON COLUMN undecided_ag.issues.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.issues.updated_at IS '更新日時';
