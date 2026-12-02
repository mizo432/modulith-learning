-- Story Map Personaの対応表を作成します（UC-BL-023 Persona設定、INF-BL-19）。
CREATE TABLE undecided_ag.story_map_personas (
    id BIGINT PRIMARY KEY,
    story_map_id BIGINT NOT NULL,
    persona_id BIGINT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT uq_story_map_personas_map_persona UNIQUE (story_map_id, persona_id)
);

COMMENT ON TABLE undecided_ag.story_map_personas IS 'Story Map Persona（INF-BL-19）';
COMMENT ON COLUMN undecided_ag.story_map_personas.story_map_id IS '所属するStory MapのID';
COMMENT ON COLUMN undecided_ag.story_map_personas.persona_id IS '対象PersonaのID（AG-01のPersonaマスタへの参照）';
COMMENT ON COLUMN undecided_ag.story_map_personas.created_at IS '設定日時';
