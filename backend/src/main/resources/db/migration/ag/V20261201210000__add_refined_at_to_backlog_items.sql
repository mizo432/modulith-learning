-- リファインメント完了日時をバックログ項目に追加します（UC-BL-018）。
ALTER TABLE undecided_ag.backlog_items ADD COLUMN refined_at TIMESTAMP;

COMMENT ON COLUMN undecided_ag.backlog_items.refined_at IS 'リファインメント完了日時（UC-BL-018）。未実施の場合はNULL';
