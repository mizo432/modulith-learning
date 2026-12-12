-- Reviewフィードバックの対応方針（INF-SR-06、UC-SR-009、Issue #1090）を保存するテーブルを作成します。
-- 対応方針は独自の ID・作成日時・更新日時を持つリソースのため、sprint_review_feedbacks の列にせず別の集約（DDD モデル候補 AG-LR-06）の
-- テーブルとして新設します。対応方針はフィードバックごとに 1 件（INF-SR-06 単一性）のため feedback_id に一意制約を張り、決め直しは同じ行を
-- 更新します。FK は同じスキーマ（モジュール内）の sprint_review_feedbacks だけに張ります。
-- 正本どうしの矛盾は、項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性・画面仕様 の優先順位で次のように扱います。
--   ・対応方針の値: EVT-SR-009・SR-04 の「対応/延期/見送り」ではなく、UC-SR-009 基本フロー6・INF-SR-13 の 6 種類のコード値とします。
--   ・判断理由: EVT-SR-009・SR-04 では任意・1000 文字ですが、UC-SR-009（基本フロー7・制約2）と INF-SR-06 に従い全方針で必須とし、
--     項目辞書・物理データモデルに長さの定義がないため上限を設けない TEXT とします。
--   ・確認対象者・確認事項: INF-SR-06 に属性はありませんが、UC-SR-009 代替フロー6b に従い追加情報を確認（NEED_INFO）のときだけ記録します。
--   ・判断者: INF-SR-06 では String ですが、記録者（recorded_by）と同じく従業員の ID（BIGINT）とします。
-- 対応方針の最大文字数 20 は ReviewFeedbackDisposition.DISPOSITION_MAX_LENGTH、確認対象者の最大文字数 100 は
-- ReviewFeedbackDisposition.CONFIRMATION_TARGET_MAX_LENGTH と一致させます。
CREATE TABLE undecided_ag.sprint_review_feedback_dispositions
(
    id                  BIGINT       NOT NULL PRIMARY KEY,
    feedback_id         BIGINT       NOT NULL,
    disposition         VARCHAR(20)  NOT NULL,
    reason              TEXT         NOT NULL,
    confirmation_target VARCHAR(100),
    confirmation_items  TEXT,
    decided_by          BIGINT       NOT NULL,
    created_at          TIMESTAMP    NOT NULL,
    updated_at          TIMESTAMP,
    version             BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT fk_sprint_review_feedback_dispositions_feedback FOREIGN KEY (feedback_id) REFERENCES undecided_ag.sprint_review_feedbacks (id),
    CONSTRAINT uk_sprint_review_feedback_dispositions_feedback UNIQUE (feedback_id),
    CONSTRAINT ck_sprint_review_feedback_dispositions_disposition CHECK (disposition IN ('ADD_BACKLOG', 'MODIFY_STORY', 'INVESTIGATE', 'HOLD', 'NO_ACTION', 'NEED_INFO'))
);

COMMENT ON TABLE undecided_ag.sprint_review_feedback_dispositions IS 'Reviewフィードバックの対応方針（INF-SR-06）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.id IS '対応方針の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.feedback_id IS 'フィードバックのID（フィードバックごとに1件）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.disposition IS '対応方針（ADD_BACKLOG: バックログに追加、MODIFY_STORY: 既存Storyを変更、INVESTIGATE: 調査する、HOLD: 保留、NO_ACTION: 対応しない、NEED_INFO: 追加情報を確認）。EVT-SR-009・SR-04の「対応/延期/見送り」は正本でないため使わない';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.reason IS '判断理由（全方針で必須。EVT-SR-009・SR-04の任意・1000文字はUC本文が優先するため採らず、上限なし）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.confirmation_target IS '確認対象者（NEED_INFOのときだけ記録、UC-SR-009 代替フロー6b。INF-SR-06にない属性）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.confirmation_items IS '確認事項（NEED_INFOのときだけ記録、UC-SR-009 代替フロー6b。INF-SR-06にない属性）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.decided_by IS '判断した従業員のID（INF-SR-06の判断者。Stringではなく従業員IDとする）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.created_at IS '作成日時（初めて決定した日時）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.updated_at IS '更新日時（最後に決め直した日時。決め直していなければNULL）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedback_dispositions.version IS '楽観ロック用のバージョン';
