-- UC-BL-005: フィードバックに判断理由を追加する
ALTER TABLE undecided_ag.feedbacks ADD COLUMN handling_reason TEXT;
