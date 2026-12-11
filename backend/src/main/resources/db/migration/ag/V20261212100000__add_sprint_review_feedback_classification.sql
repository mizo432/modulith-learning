-- Reviewフィードバックの分類（UC-SR-008、Issue #1089）のための列を sprint_review_feedbacks に追加します。
-- 分類は INF-SR-05 の属性（INF-SR-12 フィードバック分類を多対1で参照、任意）のため、別テーブルにせずフィードバックの列として持ちます。
-- 分類はコード値だけを保持し、日本語ラベルはアプリ側（ReviewFeedbackCategory）で対応付けます（ADR-003）。
-- 分類の最大文字数 20 は ReviewFeedback.CATEGORY_MAX_LENGTH（項目辞書の区分値 VARCHAR(20)）と一致させます。
-- 分類で更新されるようになるため、楽観ロック用の version（項目辞書の共通項目、初期値 0）を追加し、既存の行も 0 で初期化します。
-- 分類した従業員は INF-SR-05 にないため列を持たず、イベント EVT-SR-008（ReviewFeedbackClassified）にだけ載せます。
ALTER TABLE undecided_ag.sprint_review_feedbacks
    ADD COLUMN category VARCHAR(20) NULL,
    ADD COLUMN classified_at TIMESTAMP NULL,
    ADD COLUMN version BIGINT NOT NULL DEFAULT 0;

ALTER TABLE undecided_ag.sprint_review_feedbacks
    ADD CONSTRAINT ck_sprint_review_feedbacks_category
        CHECK (category IN ('NEW_FEATURE', 'IMPROVE_FEATURE', 'BUG', 'RULE_CHANGE', 'UI_UX', 'QUESTION', 'OTHER'));

COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.category IS '分類（NEW_FEATURE: 新機能要望、IMPROVE_FEATURE: 既存機能改善、BUG: 不具合、RULE_CHANGE: 業務ルール変更、UI_UX: UI/UX改善、QUESTION: 質問・確認、OTHER: その他。未分類はNULL）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.classified_at IS '分類日時（未分類はNULL）';
COMMENT ON COLUMN undecided_ag.sprint_review_feedbacks.version IS '楽観ロック用のバージョン';
