-- Kano評価（INF-DIS-10 Kano評価結果、UC-DIS-022）テーブルを作成します。
CREATE TABLE undecided_ag.kano_evaluations
(
    id                      BIGINT      NOT NULL PRIMARY KEY,
    request_id              BIGINT      NOT NULL,
    question_id             VARCHAR(50),
    functional_question     TEXT        NOT NULL,
    non_functional_question TEXT        NOT NULL,
    response_count          INTEGER     CHECK (response_count >= 0),
    classification          VARCHAR(20)
                            CHECK (classification IN ('MUST_BE', 'ONE_DIMENSIONAL', 'ATTRACTIVE', 'INDIFFERENT', 'REVERSE')),
    created_at              TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at              TIMESTAMP   NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_kano_evaluations_request FOREIGN KEY (request_id)
        REFERENCES undecided_ag.requests (id) ON DELETE RESTRICT
);

CREATE INDEX idx_kano_evaluations_request_id ON undecided_ag.kano_evaluations (request_id);

COMMENT ON TABLE undecided_ag.kano_evaluations IS 'Kano評価（INF-DIS-10 Kano評価結果）';
COMMENT ON COLUMN undecided_ag.kano_evaluations.id IS 'Kano評価の一意な識別子';
COMMENT ON COLUMN undecided_ag.kano_evaluations.request_id IS '評価対象の要望のID';
COMMENT ON COLUMN undecided_ag.kano_evaluations.question_id IS '質問ID';
COMMENT ON COLUMN undecided_ag.kano_evaluations.functional_question IS '機能的質問（機能がある場合の質問、UC-DIS-022 で必須）';
COMMENT ON COLUMN undecided_ag.kano_evaluations.non_functional_question IS '非機能的質問（機能がない場合の質問、UC-DIS-022 で必須）';
COMMENT ON COLUMN undecided_ag.kano_evaluations.response_count IS '回答数（UC-DIS-023 で設定）';
COMMENT ON COLUMN undecided_ag.kano_evaluations.classification IS 'Kano分類（MUST_BE／ONE_DIMENSIONAL／ATTRACTIVE／INDIFFERENT／REVERSE、UC-DIS-023 で設定）';
COMMENT ON COLUMN undecided_ag.kano_evaluations.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.kano_evaluations.updated_at IS '更新日時';
