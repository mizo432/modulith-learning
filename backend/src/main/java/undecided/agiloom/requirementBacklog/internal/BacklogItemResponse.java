package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.BacklogItemStatus;
import undecided.agiloom.requirementBacklog.spi.QualityCategory;
import undecided.supporting.snowflake.SnowflakeId;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class BacklogItemResponse {
  private SnowflakeId id;
  private String title;
  @Nullable private String description;
  private BacklogItemStatus status;
  private String statusLabel;
  @Nullable private Integer priority;
  @Nullable private SnowflakeId creatorEmployeeId;
  private String creatorName;
  @Nullable private String sprintId;
  @Nullable private String scrumTeamId;
  @Nullable private String parentItemId;
  @Nullable private Integer value;
  @Nullable private QualityCategory qualityCategory;
  @Nullable private String qualityCategoryLabel;
  @Nullable private Integer storyPoint;
  @Nullable private String businessRuleContent;
  @Nullable private String businessRuleException;
  @Nullable private String businessRuleAcceptanceCriteria;
  @Nullable private LocalDateTime refinedAt;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
  private List<BacklogItemAttachmentResponse> attachments;
  private int dependencyCount;
  private boolean dependenciesSatisfied;
}
