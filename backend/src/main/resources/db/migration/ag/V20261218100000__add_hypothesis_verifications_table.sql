-- 仮説検証（INF-AD-06）のテーブルを作成します（UC-AD-013、Issue #786）。
-- 物理モデルに INF-AD-06 の定義がないため、項目辞書（INF-AD-06）から列を決めています（docs/plans/issue-786-plan.md）。
-- AG-01 の仮説（hypotheses）とは別の情報のため、別のテーブルにします（H11）。
-- 1 つのリリース計画に複数の仮説検証が関連付くため（INF-AD-01 と多対1）、仮説名の一意性は計画ごとにします（H5）。
-- 同じモジュール・同じスキーマの releases を参照するため FK を張ります。
-- 仮説内容は 1000 文字以内（UC-AD-013 制約2、H1）。仮説名・期待結果・検証結果の桁数は EVT-AD-009 の制約に合わせます（H2・H3）。
-- 検証結果は任意です。状態は検証中・検証完了の 2 値です（H4）。作成者は従業員の Snowflake ID で持ちます（H8）。
-- 検証方法・検証期間は書き込む UC がないため列を作りません（H6）。
CREATE TABLE undecided_ag.hypothesis_verifications
(
    id                  BIGINT        NOT NULL PRIMARY KEY,
    release_plan_id     BIGINT        NOT NULL REFERENCES undecided_ag.releases (id),
    hypothesis_name     VARCHAR(255)  NOT NULL,
    hypothesis_content  VARCHAR(1000) NOT NULL,
    expected_result     VARCHAR(1000) NOT NULL,
    verification_result VARCHAR(2000),
    status              VARCHAR(20)   NOT NULL CHECK (status IN ('IN_PROGRESS', 'COMPLETED')),
    created_by          BIGINT        NOT NULL,
    version             BIGINT        NOT NULL DEFAULT 0,
    created_at          TIMESTAMP     NOT NULL,
    updated_at          TIMESTAMP     NOT NULL,
    CONSTRAINT uk_hypothesis_verifications_plan_name UNIQUE (release_plan_id, hypothesis_name)
);

COMMENT ON TABLE undecided_ag.hypothesis_verifications IS '仮説検証（INF-AD-06）';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.id IS '仮説検証の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.release_plan_id IS '関連付けたリリース計画のID';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.hypothesis_name IS '仮説名（計画の中で一意）';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.hypothesis_content IS '仮説内容';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.expected_result IS '期待結果';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.verification_result IS '検証結果（任意）';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.status IS '状態（IN_PROGRESS: 検証中, COMPLETED: 検証完了）';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.created_by IS '作成者（従業員のID）';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.hypothesis_verifications.updated_at IS '更新日時';
