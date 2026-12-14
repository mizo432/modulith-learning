-- デプロイ結果（INF-AD-03）のテーブルを作成します（UC-AD-007、Issue #780）。
-- 物理モデルに deploy_results の定義がないため、項目辞書（INF-AD-03）から列を決めています（docs/plans/issue-780-plan.md）。
-- 1 つのリリース計画に複数のデプロイ結果が関連付くため（INF-AD-01 と多対1）、release_plan_id に一意制約は張りません。
-- 同じモジュール・同じスキーマの releases を参照するため FK を張ります。
-- 環境・バージョンの桁数は EVT-AD-005 の制約（100 文字）に、ロールバック手順・エラーメッセージは長文項目の先例（5000 文字）に合わせます（D4）。
-- デプロイしたバージョンは、楽観ロックの version 列と区別するため deploy_version とします。
-- 実行者は従業員の Snowflake ID で持ちます（D5）。
CREATE TABLE undecided_ag.deploy_results
(
    id                 BIGINT        NOT NULL PRIMARY KEY,
    release_plan_id    BIGINT        NOT NULL REFERENCES undecided_ag.releases (id),
    environment        VARCHAR(100)  NOT NULL,
    deploy_version     VARCHAR(100)  NOT NULL,
    rollback_procedure VARCHAR(5000),
    status             VARCHAR(20)   NOT NULL CHECK (status IN ('DEPLOYING', 'SUCCESS', 'FAILED', 'ROLLBACK')),
    started_at         TIMESTAMP     NOT NULL,
    finished_at        TIMESTAMP,
    error_message      VARCHAR(5000),
    executed_by        BIGINT        NOT NULL,
    version            BIGINT        NOT NULL DEFAULT 0,
    created_at         TIMESTAMP     NOT NULL,
    updated_at         TIMESTAMP     NOT NULL
);

COMMENT ON TABLE undecided_ag.deploy_results IS 'デプロイ結果（INF-AD-03）';
COMMENT ON COLUMN undecided_ag.deploy_results.id IS 'デプロイ結果の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.deploy_results.release_plan_id IS '関連付けたリリース計画のID';
COMMENT ON COLUMN undecided_ag.deploy_results.environment IS 'デプロイ対象環境';
COMMENT ON COLUMN undecided_ag.deploy_results.deploy_version IS 'デプロイしたバージョン';
COMMENT ON COLUMN undecided_ag.deploy_results.rollback_procedure IS 'ロールバック手順（任意）';
COMMENT ON COLUMN undecided_ag.deploy_results.status IS '状態（DEPLOYING: デプロイ中, SUCCESS: 成功, FAILED: 失敗, ROLLBACK: ロールバック）';
COMMENT ON COLUMN undecided_ag.deploy_results.started_at IS 'デプロイ開始日時';
COMMENT ON COLUMN undecided_ag.deploy_results.finished_at IS 'デプロイ終了日時（デプロイ中は未設定）';
COMMENT ON COLUMN undecided_ag.deploy_results.error_message IS 'エラーメッセージ（任意）';
COMMENT ON COLUMN undecided_ag.deploy_results.executed_by IS '実行者（従業員のID）';
COMMENT ON COLUMN undecided_ag.deploy_results.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.deploy_results.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.deploy_results.updated_at IS '更新日時';
