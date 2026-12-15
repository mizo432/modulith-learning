-- レトロスペクティブ（INF-AD-08）のテーブルを作成します（UC-AD-017、Issue #790）。
-- 物理モデルに INF-AD-08 の定義がないため、情報属性一覧（INF-AD-08）から列を決めています（docs/plans/issue-790-plan.md）。
-- 1 つのスプリントにレトロスペクティブは 1 つだけのため（INF-AD-08 単一性）、sprint_id に一意制約を張ります。
-- スプリント（sprints）は別モジュール（sprintExecution）のテーブルのため、FK は張りません（R10）。
-- UC の「振り返り内容」は Keep・Problem・Try の 3 項目で、各項目は任意・2000 文字以内です（UC-AD-017 制約2、R1）。
-- 改善アクションの入力は Try として持ち、改善アクション（INF-AD-09）のテーブルは作りません（UC-AD-019 の範囲、R2）。
-- 状態は記録済・完了の 2 値で、初期状態は記録済です（R3）。
CREATE TABLE undecided_ag.retrospectives
(
    id                BIGINT        NOT NULL PRIMARY KEY,
    sprint_id         BIGINT        NOT NULL,
    held_at           TIMESTAMP     NOT NULL,
    keep_item         VARCHAR(2000),
    problem_item      VARCHAR(2000),
    try_item          VARCHAR(2000),
    participant_count INTEGER       CHECK (participant_count >= 1),
    status            VARCHAR(20)   NOT NULL CHECK (status IN ('RECORDED', 'COMPLETED')),
    created_by        BIGINT        NOT NULL,
    version           BIGINT        NOT NULL DEFAULT 0,
    created_at        TIMESTAMP     NOT NULL,
    updated_at        TIMESTAMP     NOT NULL,
    CONSTRAINT uk_retrospectives_sprint UNIQUE (sprint_id)
);

COMMENT ON TABLE undecided_ag.retrospectives IS 'レトロスペクティブ（INF-AD-08）';
COMMENT ON COLUMN undecided_ag.retrospectives.id IS 'レトロスペクティブの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.retrospectives.sprint_id IS '対象のスプリントのID（別モジュールのため FK なし）';
COMMENT ON COLUMN undecided_ag.retrospectives.held_at IS '開催日時';
COMMENT ON COLUMN undecided_ag.retrospectives.keep_item IS 'Keep（任意）';
COMMENT ON COLUMN undecided_ag.retrospectives.problem_item IS 'Problem（任意）';
COMMENT ON COLUMN undecided_ag.retrospectives.try_item IS 'Try（任意、改善アクションの入力）';
COMMENT ON COLUMN undecided_ag.retrospectives.participant_count IS '参加者数（任意）';
COMMENT ON COLUMN undecided_ag.retrospectives.status IS '状態（RECORDED: 記録済, COMPLETED: 完了）';
COMMENT ON COLUMN undecided_ag.retrospectives.created_by IS '作成者（記録した従業員のID）';
COMMENT ON COLUMN undecided_ag.retrospectives.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.retrospectives.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.retrospectives.updated_at IS '更新日時';
