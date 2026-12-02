-- Story Mappingのテーブルを作成します（UC-BL-023 第1段、INF-BL-13〜16）。
CREATE TABLE undecided_ag.story_maps (
    id BIGINT PRIMARY KEY,
    scrum_team_id BIGINT NOT NULL,
    product_id BIGINT NOT NULL,
    map_name VARCHAR(200) NOT NULL,
    description TEXT,
    creator_employee_id BIGINT NOT NULL,
    status VARCHAR(20) NOT NULL,
    map_version VARCHAR(50),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    updated_by_employee_id BIGINT,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.story_maps IS 'Story Map（INF-BL-13）';
COMMENT ON COLUMN undecided_ag.story_maps.scrum_team_id IS '対象のスクラムチームID';
COMMENT ON COLUMN undecided_ag.story_maps.product_id IS '対象プロダクトID';
COMMENT ON COLUMN undecided_ag.story_maps.map_name IS 'マップ名';
COMMENT ON COLUMN undecided_ag.story_maps.description IS 'マップの説明';
COMMENT ON COLUMN undecided_ag.story_maps.creator_employee_id IS '作成者の従業員ID';
COMMENT ON COLUMN undecided_ag.story_maps.status IS 'マップ状態（DRAFT／IN_PROGRESS／PUBLISHED）';
COMMENT ON COLUMN undecided_ag.story_maps.map_version IS 'マップのバージョン（第4段で管理）';
COMMENT ON COLUMN undecided_ag.story_maps.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.story_maps.updated_at IS '更新日時';
COMMENT ON COLUMN undecided_ag.story_maps.updated_by_employee_id IS '最終更新者の従業員ID';

CREATE TABLE undecided_ag.story_map_activities (
    id BIGINT PRIMARY KEY,
    story_map_id BIGINT NOT NULL,
    name VARCHAR(255) NOT NULL,
    description TEXT,
    persona_id BIGINT,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.story_map_activities IS 'Story Map Activity（INF-BL-14）';
COMMENT ON COLUMN undecided_ag.story_map_activities.story_map_id IS '所属するStory MapのID';
COMMENT ON COLUMN undecided_ag.story_map_activities.name IS 'Activity名';
COMMENT ON COLUMN undecided_ag.story_map_activities.description IS 'Activityの説明';
COMMENT ON COLUMN undecided_ag.story_map_activities.persona_id IS '関連ペルソナID（マスタ未実装のため値のみ保持）';
COMMENT ON COLUMN undecided_ag.story_map_activities.display_order IS '表示順';
COMMENT ON COLUMN undecided_ag.story_map_activities.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.story_map_activities.updated_at IS '更新日時';

CREATE TABLE undecided_ag.story_map_tasks (
    id BIGINT PRIMARY KEY,
    activity_id BIGINT NOT NULL,
    name VARCHAR(500) NOT NULL,
    description TEXT,
    expected_outcome TEXT,
    pain_point TEXT,
    opportunity TEXT,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL,
    version INTEGER
);

COMMENT ON TABLE undecided_ag.story_map_tasks IS 'Story Map Task（INF-BL-15）';
COMMENT ON COLUMN undecided_ag.story_map_tasks.activity_id IS '所属するActivityのID';
COMMENT ON COLUMN undecided_ag.story_map_tasks.name IS 'Task名';
COMMENT ON COLUMN undecided_ag.story_map_tasks.description IS 'Taskの説明';
COMMENT ON COLUMN undecided_ag.story_map_tasks.expected_outcome IS '期待する成果';
COMMENT ON COLUMN undecided_ag.story_map_tasks.pain_point IS '課題・ペインポイント';
COMMENT ON COLUMN undecided_ag.story_map_tasks.opportunity IS '機会';
COMMENT ON COLUMN undecided_ag.story_map_tasks.display_order IS '表示順';
COMMENT ON COLUMN undecided_ag.story_map_tasks.created_at IS '作成日時';
COMMENT ON COLUMN undecided_ag.story_map_tasks.updated_at IS '更新日時';

CREATE TABLE undecided_ag.story_map_stories (
    id BIGINT PRIMARY KEY,
    task_id BIGINT NOT NULL,
    backlog_item_id BIGINT NOT NULL,
    display_order INTEGER NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_story_map_stories_task_item UNIQUE (task_id, backlog_item_id)
);

COMMENT ON TABLE undecided_ag.story_map_stories IS 'Story Map Story配置（INF-BL-16）';
COMMENT ON COLUMN undecided_ag.story_map_stories.task_id IS '配置先TaskのID';
COMMENT ON COLUMN undecided_ag.story_map_stories.backlog_item_id IS '配置するバックログ項目のID（参照）';
COMMENT ON COLUMN undecided_ag.story_map_stories.display_order IS '表示順';
COMMENT ON COLUMN undecided_ag.story_map_stories.created_at IS '作成日時';
