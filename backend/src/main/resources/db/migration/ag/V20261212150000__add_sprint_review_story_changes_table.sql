-- 既存の Epic・Feature・Story の変更記録（UC-SR-011 既存Storyを更新する、Issue #1092）を保存するテーブルを作成します。
-- 対象項目の実体は他モジュール（requirementBacklog など）が保持するため、そのテーブルには書き込まず、変更内容・対象項目の種別と ID・
-- 根拠のフィードバックの ID をこのテーブルに保存します（設計判断R1・R2）。対象項目は ID だけで参照し、スキーマを跨ぐ FK は張りません。
-- FK は同じスキーマ（モジュール内）の sprint_review_feedbacks だけに張ります。
-- 1 行が 1 項目への 1 回の変更で、変更履歴として追記だけを行います（UC-SR-011 制約2）。同じフィードバック・同じ項目への変更を
-- 複数行持てるよう、一意制約は張りません。
-- 正本どうしの矛盾は、項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性・画面仕様 の優先順位で次のように扱います。
--   ・対象の種別: EVT-SR-011 の storyId だけではなく、UC-SR-011 の説明・制約1 に従い Story・Feature・Epic とします。
--   ・変更内容: EVT-SR-011 では任意・1000 文字ですが、UC-SR-011 基本フロー4 に従い必須とし、項目辞書の本文系の共通ルールに従い
--     上限を設けない TEXT とします。
--   ・変更理由: 自由記述の欄は持たず、根拠のフィードバックの ID（feedback_id）で表します（基本フロー5）。
-- 対象の種別の最大文字数 20 は ReviewFeedback.RELATED_ITEM_TYPE_MAX_LENGTH と一致させます。
CREATE TABLE undecided_ag.sprint_review_story_changes
(
    id             BIGINT      NOT NULL PRIMARY KEY,
    feedback_id    BIGINT      NOT NULL,
    item_type      VARCHAR(20) NOT NULL,
    item_id        BIGINT      NOT NULL,
    change_content TEXT        NOT NULL,
    changed_by     BIGINT      NOT NULL,
    changed_at     TIMESTAMP   NOT NULL,
    version        BIGINT      NOT NULL DEFAULT 0,
    CONSTRAINT fk_sprint_review_story_changes_feedback FOREIGN KEY (feedback_id) REFERENCES undecided_ag.sprint_review_feedbacks (id),
    CONSTRAINT ck_sprint_review_story_changes_item_type CHECK (item_type IN ('STORY', 'FEATURE', 'EPIC'))
);

COMMENT ON TABLE undecided_ag.sprint_review_story_changes IS '既存のEpic・Feature・Storyの変更記録（UC-SR-011の変更履歴）';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.id IS '変更記録の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.feedback_id IS '変更の根拠のフィードバックのID（UC-SR-011 基本フロー5）';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.item_type IS '変更の対象の種別（STORY: Story、FEATURE: Feature、EPIC: Epic）';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.item_id IS '変更の対象のID（他モジュールの項目をIDだけで参照する）';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.change_content IS '変更内容（必須。EVT-SR-011の任意・1000文字はUC本文が優先するため採らず、上限なし）';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.changed_by IS '変更した従業員（PO）のID';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.changed_at IS '変更日時';
COMMENT ON COLUMN undecided_ag.sprint_review_story_changes.version IS '楽観ロック用のバージョン';
