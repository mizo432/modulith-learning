-- Sprint Review のReviewフィードバック（INF-SR-05、UC-SR-007、Issue #1088）を保存するテーブルを作成します。
-- 物理モデルの sprint_reviews.feedback（TEXT 1列）では、複数件のフィードバック、発言者・記録日時、複数の関連付け（UC-SR-007 制約2）を
-- 表せないため、Sprint Review とは別の集約（DDD モデル候補 AG-LR-05）のテーブルとして新設します。sprint_reviews.feedback は使わず、変更もしません。
-- 発言者の最大文字数 100 は ReviewFeedback.SPEAKER_MAX_LENGTH、関連の種別の最大文字数 20 は
-- ReviewFeedback.RELATED_ITEM_TYPE_MAX_LENGTH と一致させます。
-- 関連先（Story・Feature・Epic）は他モジュールの管理対象のため、ID だけを保持し FK は張りません。
CREATE TABLE undecided_ag.sprint_review_feedbacks
(
    id               BIGINT       NOT NULL PRIMARY KEY,
    sprint_review_id BIGINT       NOT NULL,
    content          TEXT         NOT NULL,
    speaker          VARCHAR(100) NOT NULL,
    supplement       TEXT,
    recorded_by      BIGINT       NOT NULL,
    recorded_at      TIMESTAMP    NOT NULL,
    CONSTRAINT fk_sprint_review_feedbacks_review FOREIGN KEY (sprint_review_id) REFERENCES undecided_ag.sprint_reviews (id)
);

COMMENT ON TABLE undecided_ag.sprint_review_feedbacks IS 'Sprint ReviewのReviewフィードバック（INF-SR-05）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.id IS 'フィードバックの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.sprint_review_id IS 'Sprint ReviewのID';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.content IS '内容';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.speaker IS '発言者';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.supplement IS '補足';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.recorded_by IS '記録した従業員のID';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.recorded_at IS '記録日時';

CREATE TABLE undecided_ag.sprint_review_feedback_related_items
(
    feedback_id BIGINT      NOT NULL,
    item_order  INTEGER     NOT NULL,
    item_type   VARCHAR(20) NOT NULL,
    item_id     BIGINT      NOT NULL,
    CONSTRAINT pk_sprint_review_feedback_related_items PRIMARY KEY (feedback_id, item_order),
    CONSTRAINT fk_sprint_review_feedback_related_items_feedback FOREIGN KEY (feedback_id) REFERENCES undecided_ag.sprint_review_feedbacks (id),
    CONSTRAINT uk_sprint_review_feedback_related_items_item UNIQUE (feedback_id, item_type, item_id),
    CONSTRAINT ck_sprint_review_feedback_related_items_type CHECK (item_type IN ('STORY', 'FEATURE', 'EPIC'))
);

COMMENT ON TABLE undecided_ag.sprint_review_feedback_related_items IS 'Reviewフィードバックに関連付けたStory・Feature・Epic（UC-SR-007 制約2）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_related_items.feedback_id IS 'フィードバックのID';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_related_items.item_order IS '関連の順序（0から、指定した順）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_related_items.item_type IS '関連先の種別（STORY: Story、FEATURE: Feature、EPIC: Epic）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_related_items.item_id IS '関連先のID';

CREATE TABLE undecided_ag.sprint_review_feedback_attachments
(
    feedback_id      BIGINT  NOT NULL,
    attachment_order INTEGER NOT NULL,
    location         TEXT    NOT NULL,
    CONSTRAINT pk_sprint_review_feedback_attachments PRIMARY KEY (feedback_id, attachment_order),
    CONSTRAINT fk_sprint_review_feedback_attachments_feedback FOREIGN KEY (feedback_id) REFERENCES undecided_ag.sprint_review_feedbacks (id)
);

COMMENT ON TABLE undecided_ag.sprint_review_feedback_attachments IS 'Reviewフィードバックの添付資料の参照（UC-SR-007 基本フロー5）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_attachments.feedback_id IS 'フィードバックのID';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_attachments.attachment_order IS '添付資料の順序（0から、指定した順）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_attachments.location IS '添付資料の参照（URLまたはパス）';
