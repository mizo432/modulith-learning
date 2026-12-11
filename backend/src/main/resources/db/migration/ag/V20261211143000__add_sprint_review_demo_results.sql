-- インクリメントのデモ（UC-SR-006、Issue #1087）の記録を、デモ対象インクリメント（INF-SR-04）に追加します。
-- INF-SR-04 の操作種類は「更新」のため、準備（UC-SR-002）で作成した sprint_review_demo_targets の行に列を追加して更新します。
-- 説明は既存の description 列を更新します。実施結果・失敗の理由は項目辞書の「説明」「結果」に合わせて TEXT（上限なし）とします。
-- 成否（demo_outcome）はコード値だけを保持し、日本語ラベルはアプリ側（DemoOutcome）で対応付けます（ADR-003）。
-- 最大文字数 20 は SprintReviewDemoTarget.DEMO_OUTCOME_MAX_LENGTH と一致させます（ADR-002）。
-- デモしていない行は 4 列とも NULL です。
ALTER TABLE undecided_ag.sprint_review_demo_targets
    ADD COLUMN demo_outcome    VARCHAR(20),
    ADD COLUMN demo_result     TEXT,
    ADD COLUMN failure_reason  TEXT,
    ADD COLUMN demonstrated_at TIMESTAMP,
    ADD CONSTRAINT ck_sprint_review_demo_targets_outcome CHECK (demo_outcome IN ('SUCCEEDED', 'FAILED'));

COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.demo_outcome IS 'デモの成否（SUCCEEDED / FAILED、未デモは NULL）';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.demo_result IS 'デモの実施結果';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.failure_reason IS 'デモの失敗の理由（成否が FAILED のときだけ）';
COMMENT ON COLUMN undecided_ag.sprint_review_demo_targets.demonstrated_at IS 'デモの実施日時';
