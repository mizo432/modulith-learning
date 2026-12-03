-- フィードバックに分類（VAR-BL-08）を追加します（#1109）。
ALTER TABLE undecided_ag.feedbacks ADD COLUMN category VARCHAR(30);

COMMENT ON COLUMN undecided_ag.feedbacks.category IS '分類（VAR-BL-08 フィードバックカテゴリ）';
