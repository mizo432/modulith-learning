-- バックログ項目の変更履歴テーブルを作成します（UC-BL-020）。
CREATE TABLE undecided_ag.backlog_item_change_histories (
    id BIGINT PRIMARY KEY,
    backlog_item_id BIGINT NOT NULL,
    change_type VARCHAR(32) NOT NULL,
    from_status VARCHAR(32),
    to_status VARCHAR(32),
    previous_sprint_id BIGINT,
    sprint_id BIGINT,
    actor_employee_id BIGINT NOT NULL,
    occurred_at TIMESTAMP NOT NULL
);

COMMENT ON TABLE undecided_ag.backlog_item_change_histories IS 'バックログ項目の変更履歴';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.backlog_item_id IS '対象のバックログ項目ID（INF-BL-01）';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.change_type IS '変更種別（STATUS_CHANGE／SPRINT_ASSIGNMENT）';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.from_status IS '変更前のステータス（ステータス変更の場合）';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.to_status IS '変更後のステータス（ステータス変更の場合）';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.previous_sprint_id IS '変更前のスプリントID（スプリント割当変更の場合。未割当はNULL）';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.sprint_id IS '変更後のスプリントID（スプリント割当変更の場合。解除はNULL）';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.actor_employee_id IS '変更を実施した従業員ID';
COMMENT ON COLUMN undecided_ag.backlog_item_change_histories.occurred_at IS '変更日時';
