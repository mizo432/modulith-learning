-- Story Mapにバージョン系列IDを追加します（UC-BL-023 第4段、INF-BL-13）。
ALTER TABLE undecided_ag.story_maps ADD COLUMN series_id BIGINT;
UPDATE undecided_ag.story_maps SET series_id = id;
ALTER TABLE undecided_ag.story_maps ALTER COLUMN series_id SET NOT NULL;
COMMENT ON COLUMN undecided_ag.story_maps.series_id IS 'バージョン系列ID';
