-- Story MappingのRelease Sliceテーブルを作成します（UC-BL-023 第2段、INF-BL-17・18）。
CREATE TABLE undecided_ag.story_map_release_slices (
    id BIGINT PRIMARY KEY,
    story_map_id BIGINT NOT NULL,
    name VARCHAR(200) NOT NULL,
    description TEXT,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.story_map_release_slices IS 'Story Map Release Slice（INF-BL-17）';
COMMENT ON COLUMN undecided_ag.story_map_release_slices.story_map_id IS '所属するStory MapのID';
COMMENT ON COLUMN undecided_ag.story_map_release_slices.name IS 'スライス名';
COMMENT ON COLUMN undecided_ag.story_map_release_slices.description IS '提供価値の説明';
COMMENT ON COLUMN undecided_ag.story_map_release_slices.display_order IS '表示順';
COMMENT ON COLUMN undecided_ag.story_map_release_slices.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.story_map_release_slices.updated_at IS '更新日時';

CREATE TABLE undecided_ag.release_slice_stories (
    id BIGINT PRIMARY KEY,
    release_slice_id BIGINT NOT NULL,
    backlog_item_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_release_slice_stories_slice_item UNIQUE (release_slice_id, backlog_item_id)
);

COMMENT ON TABLE undecided_ag.release_slice_stories IS 'Release Slice Story（INF-BL-18）';
COMMENT ON COLUMN undecided_ag.release_slice_stories.release_slice_id IS '所属するRelease SliceのID';
COMMENT ON COLUMN undecided_ag.release_slice_stories.backlog_item_id IS '割り当てるバックログ項目のID（参照）';
COMMENT ON COLUMN undecided_ag.release_slice_stories.created_at IS '割り当て日時';
