-- 改善アクション（INF-AD-09）に進捗の列を追加します（UC-AD-020、Issue #793）。
-- UC-AD-020 は進捗と状態を別の項目として修正するため、状態とは別の自由記述の列として持ちます（docs/plans/issue-793-plan.md P1）。
-- 記録（UC-AD-019）では進捗を入力せず、既存の行もあるため、NULL を許します。必須（制約1）は更新時にアプリで検証します。
-- 最大文字数は項目辞書・INF・UC に定めがないため、EVT-AD-013 の更新内容（2000 文字）に合わせます（P2）。
-- 適用済みの作成スクリプト（V20261221100000）は書き換えません。
ALTER TABLE undecided_ag.improvement_actions
    ADD COLUMN progress VARCHAR(2000);

COMMENT ON COLUMN undecided_ag.improvement_actions.progress IS '進捗（UC-AD-020 で更新するまでは NULL）';
