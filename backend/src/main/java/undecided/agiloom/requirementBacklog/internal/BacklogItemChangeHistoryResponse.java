package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeHistory;
import undecided.agiloom.requirementBacklog.spi.BacklogItemChangeType;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 変更履歴レスポンス（UC-BL-020）。 */
@Data
@Builder
class BacklogItemChangeHistoryResponse {
  private SnowflakeId id;
  private SnowflakeId backlogItemId;
  private BacklogItemChangeType changeType;
  @Nullable private BacklogItemStatus fromStatus;
  @Nullable private BacklogItemStatus toStatus;
  @Nullable private SnowflakeId previousSprintId;
  @Nullable private SnowflakeId sprintId;
  private SnowflakeId actorEmployeeId;
  private LocalDateTime occurredAt;

  static BacklogItemChangeHistoryResponse from(BacklogItemChangeHistory history) {
    return BacklogItemChangeHistoryResponse.builder()
        .id(history.getId())
        .backlogItemId(history.getBacklogItemId())
        .changeType(history.getChangeType())
        .fromStatus(history.getFromStatus())
        .toStatus(history.getToStatus())
        .previousSprintId(nullIfEmpty(history.getPreviousSprintId()))
        .sprintId(nullIfEmpty(history.getSprintId()))
        .actorEmployeeId(history.getActorEmployeeId())
        .occurredAt(history.getOccurredAt())
        .build();
  }

  private static @Nullable SnowflakeId nullIfEmpty(@Nullable SnowflakeId id) {
    return id == null || id == SnowflakeId.EMPTY || id.value() == null ? null : id;
  }
}
