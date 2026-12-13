-- リリース計画（INF-AD-01）のテーブルを作成します（UC-AD-001、Issue #774）。
-- 物理モデル（docs/23 詳細設計書 23. releases）を基に、項目辞書（INF-AD-01）を優先して列を決めています
-- （docs/plans/issue-774-plan.md の D1〜D11）。
-- 状態は INF-AD-01 の 5 値とし、物理モデルの RELEASED・CANCELLED は採りません。release_code は INF-AD-01 にないため持ちません。
-- 対象プロダクト（products）は他モジュール（productDiscovery）の管理対象のため、FK は張らず ID で参照します。
-- 同じプロダクトで、リリース名と対象バージョンが同じ計画は 1 つだけ（INF-AD-01 の同一性・単一性）を一意制約で担保します。
CREATE TABLE undecided_ag.releases
(
    id             BIGINT        NOT NULL PRIMARY KEY,
    product_id     BIGINT        NOT NULL,
    name           VARCHAR(100)  NOT NULL,
    target_version VARCHAR(100)  NOT NULL,
    planned_date   DATE          NOT NULL,
    dependencies   VARCHAR(1000),
    status         VARCHAR(20)   NOT NULL CHECK (status IN ('PLANNED', 'PREPARING', 'PREPARED', 'IN_PROGRESS', 'COMPLETED')),
    created_by     BIGINT        NOT NULL,
    version        BIGINT        NOT NULL DEFAULT 0,
    created_at     TIMESTAMP     NOT NULL,
    updated_at     TIMESTAMP     NOT NULL,
    CONSTRAINT uk_releases_product_name_version UNIQUE (product_id, name, target_version)
);

COMMENT ON TABLE undecided_ag.releases IS 'リリース計画（INF-AD-01）';
COMMENT ON COLUMN undecided_ag.releases.id IS 'リリース計画の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.releases.product_id IS '対象プロダクトのID';
COMMENT ON COLUMN undecided_ag.releases.name IS 'リリース名';
COMMENT ON COLUMN undecided_ag.releases.target_version IS '対象バージョン';
COMMENT ON COLUMN undecided_ag.releases.planned_date IS '計画日付';
COMMENT ON COLUMN undecided_ag.releases.dependencies IS '依存関係（任意）';
COMMENT ON COLUMN undecided_ag.releases.status IS '状態（PLANNED: 計画中, PREPARING: 準備中, PREPARED: 準備完了, IN_PROGRESS: 実施中, COMPLETED: 完了）';
COMMENT ON COLUMN undecided_ag.releases.created_by IS '作成者（従業員のID）';
COMMENT ON COLUMN undecided_ag.releases.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.releases.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.releases.updated_at IS '更新日時';
