package undecided.agiloom.requirementBacklog.internal;

import lombok.Builder;
import org.jspecify.annotations.NonNull;
import undecided.supporting.snowflake.SnowflakeId;

/** Story MapへのPersona設定コマンド（UC-BL-023、INF-BL-19）。 */
@Builder
record SetStoryMapPersonaCommand(
    @NonNull SnowflakeId storyMapId,
    @NonNull SnowflakeId personaId,
    @NonNull SnowflakeId actorEmployeeId) {}
