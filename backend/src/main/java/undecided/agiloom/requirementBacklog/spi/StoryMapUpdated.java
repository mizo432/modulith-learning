package undecided.agiloom.requirementBacklog.spi;

import java.time.LocalDateTime;
import undecided.supporting.snowflake.SnowflakeId;

/**
 * Story Mapが更新されたことを示すドメインイベント（EVT-BL-022）。
 *
 * @param storyMapId 更新されたStory MapのID
 * @param scrumTeamId Story Mapが属するスクラムチームID
 * @param actorEmployeeId 更新した従業員ID
 * @param occurredAt 発生日時
 */
public record StoryMapUpdated(
    SnowflakeId storyMapId, SnowflakeId scrumTeamId, SnowflakeId actorEmployeeId, LocalDateTime occurredAt) {}
