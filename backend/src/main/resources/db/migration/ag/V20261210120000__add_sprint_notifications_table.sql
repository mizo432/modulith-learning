-- 通知（INF-SP-06）のテーブルを作成します（UC-SP-013、Issue #1071）。
-- 受信者（チームメンバー）・プロダクトは他モジュールの管理対象のため、FK は張らず ID 参照とします。
-- 通知（NT）領域の undecided_nt.notifications とは別のテーブルです。
CREATE TABLE undecided_ag.notifications
(
    id           BIGINT       NOT NULL PRIMARY KEY,
    recipient_id BIGINT       NOT NULL,
    product_id   BIGINT       NOT NULL,
    title        VARCHAR(200) NOT NULL,
    content      TEXT         NOT NULL,
    type         VARCHAR(20)  NOT NULL CHECK (type IN ('MENTION', 'ASSIGNEE_CHANGE', 'DUE_DATE', 'AWAITING_DECISION')),
    is_read      BOOLEAN      NOT NULL DEFAULT FALSE,
    version      BIGINT       NOT NULL DEFAULT 0,
    created_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_at   TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    deleted_at   TIMESTAMP
);

CREATE INDEX idx_notifications_recipient_id ON undecided_ag.notifications (recipient_id);
CREATE INDEX idx_notifications_is_read ON undecided_ag.notifications (is_read);

COMMENT ON TABLE undecided_ag.notifications IS '通知（INF-SP-06）';
COMMENT ON COLUMN undecided_ag.notifications.id IS '通知の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.notifications.recipient_id IS '通知先（受信者）の従業員ID';
COMMENT ON COLUMN undecided_ag.notifications.product_id IS '所属プロダクトのID（対象スプリントのプロダクト）';
COMMENT ON COLUMN undecided_ag.notifications.title IS '通知タイトル（200文字以内。【種別ラベル】作業内容 で生成）';
COMMENT ON COLUMN undecided_ag.notifications.content IS '通知内容（2000文字以内）';
COMMENT ON COLUMN undecided_ag.notifications.type IS '通知種別（MENTION: メンション, ASSIGNEE_CHANGE: 担当変更, DUE_DATE: 期限, AWAITING_DECISION: 判断待ち）';
COMMENT ON COLUMN undecided_ag.notifications.is_read IS '既読フラグ';
COMMENT ON COLUMN undecided_ag.notifications.version IS '楽観ロック用のバージョン';
COMMENT ON COLUMN undecided_ag.notifications.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.notifications.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.notifications.deleted_at IS '論理削除日時。nullの場合は未削除';
