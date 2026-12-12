-- Review決定事項（INF-SR-08）と、その継続確認事項である Reviewアクション（INF-SR-09）を保存するテーブルを作成します（UC-SR-012、Issue #1093）。
-- 決定事項は Sprint Review とは別の集約のテーブルとし、開催中に決定事項を順に追加しても（代替フロー2a）Sprint Review の version を競合させません。
-- 1 つの Sprint Review に複数の決定事項を記録できるため、sprint_review_id に一意制約は張りません。
-- 継続確認事項は決定事項の集約の一部として、決定事項 ID（decision_id）と入力した順（action_order）で保存します。
-- FK は同じスキーマ（モジュール内）の sprint_reviews と sprint_review_decisions だけに張ります。
-- 正本どうしの矛盾は、項目辞書 ＞ 物理データモデル ＞ UC 本文 ＞ EVT 属性・画面仕様 の優先順位で次のように扱います。
--   ・決定事項・議論内容: EVT-SR-012・SR-03 画面では 1000 文字・2000 文字ですが、項目辞書の本文系（TEXT 無制限）に従い上限を設けません。
--   ・決定理由: EVT-SR-012 にはありませんが、UC-SR-012 制約1 と INF-SR-08 #4 に従い必須とします。
--   ・担当者・期限: INF-SR-09 では必須ですが、UC-SR-012 基本フロー5（任意）に従い NULL を許します。
--   ・状態（INF-SR-09 #6）: 取りうる値と遷移が定義されていないため持ちません。
--   ・更新日時（INF-SR-08 #6、INF-SR-09 #8）: UC-SR-012 に更新する操作がないため持ちません。
--   ・議論内容: INF-SR-10 Review議論は UC-SR-012 の関連情報にないため別テーブルにせず、決定事項の任意列とします。
-- 担当者の最大文字数 100 は ReviewAction.ASSIGNEE_MAX_LENGTH（項目辞書の氏名 VARCHAR(100)）と一致させます。
CREATE TABLE undecided_ag.sprint_review_decisions
(
    id               BIGINT    NOT NULL PRIMARY KEY,
    sprint_review_id BIGINT    NOT NULL,
    decision         TEXT      NOT NULL,
    reason           TEXT      NOT NULL,
    discussion       TEXT,
    recorded_by      BIGINT    NOT NULL,
    recorded_at      TIMESTAMP NOT NULL,
    version          BIGINT    NOT NULL DEFAULT 0,
    CONSTRAINT fk_sprint_review_decisions_review FOREIGN KEY (sprint_review_id) REFERENCES undecided_ag.sprint_reviews (id)
);

CREATE TABLE undecided_ag.sprint_review_actions
(
    id               BIGINT       NOT NULL PRIMARY KEY,
    decision_id      BIGINT       NOT NULL,
    sprint_review_id BIGINT       NOT NULL,
    content          TEXT         NOT NULL,
    assignee         VARCHAR(100),
    due_date         DATE,
    action_order     INTEGER      NOT NULL,
    created_at       TIMESTAMP    NOT NULL,
    CONSTRAINT fk_sprint_review_actions_decision FOREIGN KEY (decision_id) REFERENCES undecided_ag.sprint_review_decisions (id),
    CONSTRAINT fk_sprint_review_actions_review FOREIGN KEY (sprint_review_id) REFERENCES undecided_ag.sprint_reviews (id)
);

CREATE INDEX idx_sprint_review_decisions_review ON undecided_ag.sprint_review_decisions (sprint_review_id);
CREATE INDEX idx_sprint_review_actions_decision ON undecided_ag.sprint_review_actions (decision_id);

COMMENT ON TABLE undecided_ag.sprint_review_decisions IS 'Review決定事項（INF-SR-08）';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.id IS '決定事項の一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.sprint_review_id IS '決定事項を記録したSprint ReviewのID（1つのReviewに複数の決定事項を記録できる）';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.decision IS '決定事項（必須。EVT-SR-012の1000文字は項目辞書が優先するため採らず、上限なし）';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.reason IS '決定理由（必須、UC-SR-012 制約1）';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.discussion IS 'Review中の議論内容（任意。EVT-SR-012の2000文字は項目辞書が優先するため採らず、上限なし）';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.recorded_by IS '記録した従業員のID';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.recorded_at IS '記録日時';
COMMENT ON COLUMN undecided_ag.sprint_review_decisions.version IS '楽観ロック用のバージョン';

COMMENT ON TABLE undecided_ag.sprint_review_actions IS 'Reviewアクション（継続確認事項、INF-SR-09）';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.id IS 'Reviewアクションの一意な識別子（Snowflake ID）';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.decision_id IS '継続確認事項が出た決定事項のID';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.sprint_review_id IS '関連するSprint ReviewのID';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.content IS '確認事項（必須）';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.assignee IS '担当者の名前（任意。INF-SR-09の必須はUC本文が優先するため採らない）';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.due_date IS '期限（任意。INF-SR-09の必須はUC本文が優先するため採らない）';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.action_order IS '決定事項の中で継続確認事項を入力した順（0から）';
COMMENT ON COLUMN undecided_ag.sprint_review_actions.created_at IS '作成日時';
