-- フィードバックから作成したバックログ候補（INF-SR-07、UC-SR-010、Issue #1091）を保存するテーブルを作成します。
-- 候補は独自の ID・作成日時を持つリソースのため、Reviewフィードバックとは別の集約のテーブルとして outcomeAdaptation の中に新設します。
-- requirementBacklog のバックログ項目には書き込まず、作成したことは EVT-SR-010 で知らせます（UC-SR-009 制約1 自動登録禁止）。
-- 1 つのフィードバックから複数の候補を作れる（INF-SR-07 フィードバックとは多対1）ため、feedback_id に一意制約は張りません。
-- FK は同じスキーマ（モジュール内）の sprint_review_feedbacks だけに張ります。
-- 正本どうしの矛盾は、項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性・画面仕様 の優先順位で次のように扱います。
--   ・タイトル: EVT-SR-010 では 255 文字ですが、項目辞書の名称（VARCHAR(200)）に従い 200 文字とします。
--   ・説明: EVT-SR-010 では 1000 文字ですが、項目辞書の説明（TEXT 無制限）に従い上限を設けません。
--   ・優先順位: INF-SR-07・EVT-SR-010 では任意ですが、UC-SR-010（基本フロー7・制約2）に従い必須とし、1 以上の整数とします。
--   ・更新日時: INF-SR-07 にありますが、UC-SR-010 に候補を更新する操作がないため持ちません。
-- 種類の最大文字数 20 は BacklogCandidate.TYPE_MAX_LENGTH、タイトルの最大文字数 200 は BacklogCandidate.TITLE_MAX_LENGTH、
-- 優先順位の下限 1 は BacklogCandidate.PRIORITY_MIN と一致させます。
CREATE TABLE undecided_ag.sprint_review_backlog_candidates
(
    id          BIGINT       NOT NULL PRIMARY KEY,
    feedback_id BIGINT       NOT NULL,
    type        VARCHAR(20)  NOT NULL,
    title       VARCHAR(200) NOT NULL,
    description TEXT,
    priority    INTEGER      NOT NULL,
    created_at  TIMESTAMP    NOT NULL,
    version     BIGINT       NOT NULL DEFAULT 0,
    CONSTRAINT fk_sprint_review_backlog_candidates_feedback FOREIGN KEY (feedback_id) REFERENCES undecided_ag.sprint_review_feedbacks (id),
    CONSTRAINT ck_sprint_review_backlog_candidates_type CHECK (type IN ('STORY', 'FEATURE', 'EPIC')),
    CONSTRAINT ck_sprint_review_backlog_candidates_priority CHECK (priority >= 1)
);

COMMENT ON TABLE undecided_ag.sprint_review_backlog_candidates IS 'フィードバックから作成したバックログ候補（INF-SR-07）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.id IS 'バックログ候補の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.feedback_id IS '元のフィードバックのID（1つのフィードバックから複数の候補を作れる）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.type IS '種類（STORY: Story、FEATURE: Feature、EPIC: Epic）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.title IS 'タイトル（必須。EVT-SR-010の255文字は項目辞書が優先するため採らず、200文字）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.description IS '説明（任意。EVT-SR-010の1000文字は項目辞書が優先するため採らず、上限なし）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.priority IS '優先順位（必須、1以上。INF-SR-07・EVT-SR-010の任意はUC本文が優先するため採らない）';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.sprint_review_backlog_candidates.version IS '楽観ロック用のバージョン';
