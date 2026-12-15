-- 改善アクション（INF-AD-09）のテーブルを作成します（UC-AD-019、Issue #792）。
-- 物理モデルに INF-AD-09 の定義がないため、情報属性一覧（INF-AD-09）から列を決めています（docs/plans/issue-792-plan.md）。
-- レトロスペクティブ 1 件に複数の改善アクションが付くため（INF-AD-08 と多対1）、独立したテーブルにし（R11）、
-- 同じモジュール・同じスキーマの retrospectives を参照する FK を張ります（関連レトロスペクティブは必須、R3）。
-- UC の「改善アクション」は内容（content）として持ち、必須・1000 文字以内です（UC-AD-019 制約1・制約2、R1）。
-- アクション名・担当者は必須で、桁数は EVT-AD-012 に合わせます（R2・R5）。期限は必須です（BUC-AD-08 制約1、R4）。
-- アクション名・担当者・期限が同じなら同じ改善アクションのため（INF-AD-09 同一性）、レトロスペクティブごとに一意制約を張ります（R7）。
-- 状態は未着手・実行中・完了・効果確認中の 4 値で、初期状態は未着手です（R8）。優先度・効果は UC の入力にないため列を作りません（R9）。
CREATE TABLE undecided_ag.improvement_actions
(
    id               BIGINT        NOT NULL PRIMARY KEY,
    retrospective_id BIGINT        NOT NULL REFERENCES undecided_ag.retrospectives (id),
    name             VARCHAR(255)  NOT NULL,
    content          VARCHAR(1000) NOT NULL,
    assignee         VARCHAR(255)  NOT NULL,
    due_date         DATE          NOT NULL,
    status           VARCHAR(20)   NOT NULL CHECK (status IN ('NOT_STARTED', 'IN_PROGRESS', 'COMPLETED', 'EFFECT_VERIFYING')),
    created_by       BIGINT        NOT NULL,
    version          BIGINT        NOT NULL DEFAULT 0,
    created_at       TIMESTAMP     NOT NULL,
    updated_at       TIMESTAMP     NOT NULL,
    CONSTRAINT uk_improvement_actions_identity UNIQUE (retrospective_id, name, assignee, due_date)
);

COMMENT ON TABLE undecided_ag.improvement_actions IS '改善アクション（INF-AD-09）';
COMMENT ON COLUMN undecided_ag.improvement_actions.id IS '改善アクションの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.improvement_actions.retrospective_id IS '関連レトロスペクティブのID';
COMMENT ON COLUMN undecided_ag.improvement_actions.name IS 'アクション名';
COMMENT ON COLUMN undecided_ag.improvement_actions.content IS '内容（UC-AD-019 の改善アクション）';
COMMENT ON COLUMN undecided_ag.improvement_actions.assignee IS '担当者の名前';
COMMENT ON COLUMN undecided_ag.improvement_actions.due_date IS '期限';
COMMENT ON COLUMN undecided_ag.improvement_actions.status IS '状態（NOT_STARTED: 未着手, IN_PROGRESS: 実行中, COMPLETED: 完了, EFFECT_VERIFYING: 効果確認中）';
COMMENT ON COLUMN undecided_ag.improvement_actions.created_by IS '作成者（記録した従業員のID）';
COMMENT ON COLUMN undecided_ag.improvement_actions.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.improvement_actions.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.improvement_actions.updated_at IS '更新日時';
