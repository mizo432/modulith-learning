-- 仮説（INF-DIS-05、UC-DIS-010）テーブルを作成します。
CREATE TABLE undecided_ag.hypotheses
(
    id                  BIGINT       NOT NULL PRIMARY KEY,
    issue_id            BIGINT       NOT NULL,
    title               VARCHAR(200) NOT NULL,
    hypothesis_content  TEXT,
    verification_method VARCHAR(200) NOT NULL,
    status              VARCHAR(20)  NOT NULL DEFAULT 'UNVERIFIED'
                        CHECK (status IN ('UNVERIFIED', 'VERIFYING', 'SUPPORTED', 'REFUTED')),
    created_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at          TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_hypotheses_issue FOREIGN KEY (issue_id)
        REFERENCES undecided_ag.issues (id) ON DELETE RESTRICT
);

CREATE INDEX idx_hypotheses_issue_id ON undecided_ag.hypotheses (issue_id);

COMMENT ON TABLE undecided_ag.hypotheses IS '仮説（INF-DIS-05）';
COMMENT ON COLUMN undecided_ag.hypotheses.id IS '仮説の一意な識別子';
COMMENT ON COLUMN undecided_ag.hypotheses.issue_id IS '関連する課題のID';
COMMENT ON COLUMN undecided_ag.hypotheses.title IS '仮説名';
COMMENT ON COLUMN undecided_ag.hypotheses.hypothesis_content IS '仮説内容';
COMMENT ON COLUMN undecided_ag.hypotheses.verification_method IS '検証方法';
COMMENT ON COLUMN undecided_ag.hypotheses.status IS '状態（UNVERIFIED／VERIFYING／SUPPORTED／REFUTED）';
COMMENT ON COLUMN undecided_ag.hypotheses.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.hypotheses.updated_at IS '更新日時';
