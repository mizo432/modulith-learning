-- バックログ項目へ業務ルールのカラムを追加します（UC-BL-014）。
-- 業務ルールは INF-BL-01（バックログ項目）の一部として項目に保持します。
ALTER TABLE undecided_ag.backlog_items ADD COLUMN business_rule_content TEXT;
ALTER TABLE undecided_ag.backlog_items ADD COLUMN business_rule_exception TEXT;
ALTER TABLE undecided_ag.backlog_items ADD COLUMN business_rule_acceptance_criteria TEXT;

COMMENT ON COLUMN undecided_ag.backlog_items.business_rule_content IS '業務ルールの内容';
COMMENT ON COLUMN undecided_ag.backlog_items.business_rule_exception IS '業務ルールの例外';
COMMENT ON COLUMN undecided_ag.backlog_items.business_rule_acceptance_criteria IS '業務ルールに付随する受入条件';
