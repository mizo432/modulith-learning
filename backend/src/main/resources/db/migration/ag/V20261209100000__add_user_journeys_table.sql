-- ユーザージャーニー（INF-DIS-08、UC-DIS-019）テーブルを作成します。
CREATE TABLE undecided_ag.user_journeys
(
    id          BIGINT       NOT NULL PRIMARY KEY,
    persona_id  BIGINT       NOT NULL,
    title       VARCHAR(200) NOT NULL,
    scene       VARCHAR(200),
    action      TEXT         NOT NULL,
    problem     TEXT         NOT NULL,
    emotion     VARCHAR(100),
    opportunity TEXT,
    created_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    CONSTRAINT fk_user_journeys_persona FOREIGN KEY (persona_id)
        REFERENCES undecided_ag.personas (id) ON DELETE RESTRICT
);

CREATE INDEX idx_user_journeys_persona_id ON undecided_ag.user_journeys (persona_id);

COMMENT ON TABLE undecided_ag.user_journeys IS 'ユーザージャーニー（INF-DIS-08）';
COMMENT ON COLUMN undecided_ag.user_journeys.id IS 'ユーザージャーニーの一意な識別子';
COMMENT ON COLUMN undecided_ag.user_journeys.persona_id IS '関連するペルソナのID';
COMMENT ON COLUMN undecided_ag.user_journeys.title IS 'ジャーニー名';
COMMENT ON COLUMN undecided_ag.user_journeys.scene IS '場面';
COMMENT ON COLUMN undecided_ag.user_journeys.action IS '行動（1000文字以内はアプリ側で検証）';
COMMENT ON COLUMN undecided_ag.user_journeys.problem IS '課題（1000文字以内はアプリ側で検証）';
COMMENT ON COLUMN undecided_ag.user_journeys.emotion IS '感情';
COMMENT ON COLUMN undecided_ag.user_journeys.opportunity IS '機会（1000文字以内はアプリ側で検証）';
COMMENT ON COLUMN undecided_ag.user_journeys.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.user_journeys.updated_at IS '更新日時';
