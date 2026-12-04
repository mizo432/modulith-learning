package undecided.agiloom.requirementBacklog.internal;

import java.util.List;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

record SplitBacklogItemCommand(
    SnowflakeId backlogItemId, SnowflakeId actorEmployeeId, @Nullable List<Child> children) {
  record Child(String title, Integer storyPoint) {}
}