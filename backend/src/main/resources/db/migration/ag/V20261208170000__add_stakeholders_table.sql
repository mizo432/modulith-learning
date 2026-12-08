-- ステークホルダー（INF-DIS-06、UC-DIS-014）テーブルを作成します。
CREATE TABLE undecided_ag.stakeholders
(
    id             BIGINT       NOT NULL PRIMARY KEY,
    name           VARCHAR(100) NOT NULL,
    organization   VARCHAR(100),
    interest       VARCHAR(200),
    impact_scope   VARCHAR(50),
    contact_method VARCHAR(50)  NOT NULL,
    registered_at  TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at     TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP
);

COMMENT ON TABLE undecided_ag.stakeholders IS 'ステークホルダー（INF-DIS-06）';
COMMENT ON COLUMN undecided_ag.stakeholders.id IS 'ステークホルダーの一意な識別子';
COMMENT ON COLUMN undecided_ag.stakeholders.name IS '名前';
COMMENT ON COLUMN undecided_ag.stakeholders.organization IS '所属組織';
COMMENT ON COLUMN undecided_ag.stakeholders.interest IS '関心事';
COMMENT ON COLUMN undecided_ag.stakeholders.impact_scope IS '影響範囲（カテゴリーコード、ADR-004）';
COMMENT ON COLUMN undecided_ag.stakeholders.contact_method IS '連絡方法（カテゴリーコード、ADR-004）';
COMMENT ON COLUMN undecided_ag.stakeholders.registered_at IS '登録日時';
COMMENT ON COLUMN undecided_ag.stakeholders.updated_at IS '更新日時';
