package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemCategory;
import undecided.agiloom.requirementBacklog.spi.UndecidedItemStatus;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class UndecidedItemResponse {
  private SnowflakeId id;
  private String scrumTeamId;
  private String title;
  private UndecidedItemCategory category;
  private String categoryLabel;
  @Nullable private String details;
  private UndecidedItemStatus status;
  private String statusLabel;
  @Nullable private String decisionContent;
  @Nullable private String rejectionReason;
  private String creatorEmployeeId;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
