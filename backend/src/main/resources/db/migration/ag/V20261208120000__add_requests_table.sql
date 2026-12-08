-- 要望（INF-DIS-04、UC-DIS-013）テーブルを作成します。
CREATE TABLE undecided_ag.requests
(
    id         BIGINT       NOT NULL PRIMARY KEY,
    issue_id   BIGINT       NOT NULL,
    title      VARCHAR(200) NOT NULL,
    content    TEXT         NOT NULL,
    submitter  VARCHAR(100),
    status     VARCHAR(20)  NOT NULL DEFAULT 'NEW'
               CHECK (status IN ('NEW', 'UNDER_REVIEW', 'ADOPTED', 'REJECTED')),
    created_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_requests_issue FOREIGN KEY (issue_id)
        REFERENCES undecided_ag.issues (id) ON DELETE RESTRICT
);

CREATE INDEX idx_requests_issue_id ON undecided_ag.requests (issue_id);

COMMENT ON TABLE undecided_ag.requests IS '要望（INF-DIS-04）';
COMMENT ON COLUMN undecided_ag.requests.id IS '要望の一意な識別子';
COMMENT ON COLUMN undecided_ag.requests.issue_id IS '関連する課題のID';
COMMENT ON COLUMN undecided_ag.requests.title IS '要望名';
COMMENT ON COLUMN undecided_ag.requests.content IS '詳細（2000文字以内はアプリ側で検証）';
COMMENT ON COLUMN undecided_ag.requests.submitter IS '提出者（氏名の自由記述）';
COMMENT ON COLUMN undecided_ag.requests.status IS '状態（NEW／UNDER_REVIEW／ADOPTED／REJECTED）';
COMMENT ON COLUMN undecided_ag.requests.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.requests.updated_at IS '更新日時';
