package undecided.agiloom.requirementBacklog.internal;

import java.time.LocalDateTime;
import lombok.Builder;
import lombok.Data;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.supporting.snowflake.SnowflakeId;

/** 受入条件レスポンス（UC-BL-015、INF-BL-02）。 */
@Data
@Builder
class AcceptanceCriterionResponse {
  private SnowflakeId id;
  private SnowflakeId backlogItemId;
  private String conditionName;
  private String description;
  @Nullable private String scenario;
  @Nullable private String expectedResult;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;

  static AcceptanceCriterionResponse from(AcceptanceCriterion criterion) {
    return AcceptanceCriterionResponse.builder()
        .id(criterion.getId())
        .backlogItemId(criterion.getBacklogItemId())
        .conditionName(criterion.getConditionName())
        .description(criterion.getDescription())
        .scenario(criterion.getScenario())
        .expectedResult(criterion.getExpectedResult())
        .createdAt(criterion.getCreatedAt())
        .updatedAt(criterion.getUpdatedAt())
        .build();
  }
}
