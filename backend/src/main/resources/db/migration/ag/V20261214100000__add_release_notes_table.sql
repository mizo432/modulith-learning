-- リリースノート（INF-AD-02）のテーブルを作成します（UC-AD-004、Issue #777）。
-- 物理モデルに release_notes の定義がないため、項目辞書（INF-AD-02）から列を決めています（docs/plans/issue-777-plan.md）。
-- リリース名・バージョンはリリース計画（releases）が持つため複製せず、release_plan_id で参照します（N3）。
-- 同じモジュール・同じスキーマの releases を参照するため FK を張ります。
-- 1 つのリリース計画にリリースノートは 1 つだけ（INF-AD-02 の単一性、INF-AD-01 と 1 対 1）を一意制約で担保します。
-- 既知の問題・アップグレード手順の桁数は資料に定めがないため、変更内容（UC-AD-004 制約2）と同じ 5000 文字とします（N2）。
CREATE TABLE undecided_ag.release_notes
(
    id                   BIGINT        NOT NULL PRIMARY KEY,
    release_plan_id      BIGINT        NOT NULL REFERENCES undecided_ag.releases (id),
    changes              VARCHAR(5000) NOT NULL,
    known_issues         VARCHAR(5000),
    upgrade_instructions VARCHAR(5000),
    status               VARCHAR(20)   NOT NULL CHECK (status IN ('DRAFT', 'PUBLISHED')),
    published_at         TIMESTAMP,
    created_by           BIGINT        NOT NULL,
    version              BIGINT        NOT NULL DEFAULT 0,
    created_at           TIMESTAMP     NOT NULL,
    updated_at           TIMESTAMP     NOT NULL,
    CONSTRAINT uk_release_notes_release_plan UNIQUE (release_plan_id)
);

COMMENT ON TABLE undecided_ag.release_notes IS 'リリースノート（INF-AD-02）';
COMMENT ON COLUMN undecided_ag.release_notes.id IS 'リリースノートの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.release_notes.release_plan_id IS '対象のリリース計画のID';
COMMENT ON COLUMN undecided_ag.release_notes.changes IS '変更内容';
COMMENT ON COLUMN undecided_ag.release_notes.known_issues IS '既知の問題（任意）';
COMMENT ON COLUMN undecided_ag.release_notes.upgrade_instructions IS 'アップグレード手順（任意）';
COMMENT ON COLUMN undecided_ag.release_notes.status IS '状態（DRAFT: ドラフト, PUBLISHED: 公開）';
COMMENT ON COLUMN undecided_ag.release_notes.published_at IS '公開日時（ドラフトの間は未設定）';
COMMENT ON COLUMN undecided_ag.release_notes.created_by IS '作成者（従業員のID）';
COMMENT ON COLUMN undecided_ag.release_notes.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.release_notes.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.release_notes.updated_at IS '更新日時';
