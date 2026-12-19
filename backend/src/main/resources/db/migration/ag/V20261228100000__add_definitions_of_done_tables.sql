-- スクラムチームの Definition of Done（INF-QL-01）と完成基準の項目のテーブルを作成します（UC-QL-001、Issue #1033）。
-- 項目辞書・物理データモデルに DoD の定義がないため、列と桁数は計画で決めています（docs/plans/issue-1033-plan.md）。
-- DoD はスクラムチームごとに 1 つだけ定義します。スクラムチームは別モジュール（productDiscovery）の情報のため FK を張りません。
-- 完成基準の項目は同じモジュール・同じスキーマの definitions_of_done を参照するため FK を張ります。
-- 各項目は 500 文字以内です（UC-QL-001 制約2）。
CREATE TABLE undecided_ag.definitions_of_done
(
    id            BIGINT       NOT NULL PRIMARY KEY,
    scrum_team_id BIGINT       NOT NULL,
    title         VARCHAR(100) NOT NULL,
    created_by    BIGINT       NOT NULL,
    version       BIGINT       NOT NULL DEFAULT 0,
    created_at    TIMESTAMP    NOT NULL,
    updated_at    TIMESTAMP    NOT NULL,
    CONSTRAINT uk_definitions_of_done_scrum_team UNIQUE (scrum_team_id)
);

COMMENT ON TABLE undecided_ag.definitions_of_done IS 'スクラムチームのDefinition of Done（INF-QL-01）';
COMMENT ON COLUMN undecided_ag.definitions_of_done.id IS 'DoDの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.definitions_of_done.scrum_team_id IS 'DoDを定義したスクラムチームのID（チームごとに一意）';
COMMENT ON COLUMN undecided_ag.definitions_of_done.title IS 'タイトル';
COMMENT ON COLUMN undecided_ag.definitions_of_done.created_by IS '定義者（従業員のID）';
COMMENT ON COLUMN undecided_ag.definitions_of_done.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.definitions_of_done.created_at IS '定義日時';
COMMENT ON COLUMN undecided_ag.definitions_of_done.updated_at IS '更新日時';

CREATE TABLE undecided_ag.definition_of_done_criteria
(
    id                    BIGINT       NOT NULL PRIMARY KEY,
    definition_of_done_id BIGINT       NOT NULL REFERENCES undecided_ag.definitions_of_done (id),
    content               VARCHAR(500) NOT NULL,
    display_order         INTEGER      NOT NULL
);

COMMENT ON TABLE undecided_ag.definition_of_done_criteria IS 'Definition of Doneの完成基準の項目';
COMMENT ON COLUMN undecided_ag.definition_of_done_criteria.id IS '項目の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.definition_of_done_criteria.definition_of_done_id IS '項目が属するDoDのID';
COMMENT ON COLUMN undecided_ag.definition_of_done_criteria.content IS '項目の内容（500文字以内）';
COMMENT ON COLUMN undecided_ag.definition_of_done_criteria.display_order IS 'DoDの中での表示順（入力の順、0始まり）';
