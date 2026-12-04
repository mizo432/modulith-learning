-- Story Map変更履歴（INF-BL-21、UC-BL-023 第3段）
CREATE TABLE undecided_ag.story_map_change_histories (
    id BIGINT NOT NULL,
    story_map_id BIGINT NOT NULL,
    change_type VARCHAR(20) NOT NULL,
    target_entity VARCHAR(50),
    target_id BIGINT,
    change_content VARCHAR(2000),
    changed_by_id BIGINT NOT NULL,
    changed_at TIMESTAMP NOT NULL,
    PRIMARY KEY (id)
);
COMMENT ON TABLE undecided_ag.story_map_change_histories IS 'Story Map変更履歴（INF-BL-21）';
COMMENT ON COLUMN undecided_ag.story_map_change_histories.change_type IS '変更タイプ（CREATE／UPDATE／DELETE／REORDER／VERSION）';
COMMENT ON COLUMN undecided_ag.story_map_change_histories.target_entity IS '変更対象のエンティティ種別';
COMMENT ON COLUMN undecided_ag.story_map_change_histories.change_content IS '変更内容の詳細（最大2000文字）';
CREATE INDEX idx_story_map_change_histories_map ON undecided_ag.story_map_change_histories (story_map_id, changed_at DESC);
