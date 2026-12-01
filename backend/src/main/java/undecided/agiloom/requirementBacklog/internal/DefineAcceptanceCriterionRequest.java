package undecided.agiloom.requirementBacklog.internal;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.requirementBacklog.spi.AcceptanceCriterion;
import undecided.supporting.snowflake.SnowflakeId;

/** 受入条件定義リクエスト（UC-BL-015）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
class DefineAcceptanceCriterionRequest {
  @NotBlank
  @Size(max = AcceptanceCriterion.TEXT_MAX_LENGTH)
  private String conditionName;

  @NotBlank
  @Size(max = AcceptanceCriterion.TEXT_MAX_LENGTH)
  private String description;

  @Size(max = AcceptanceCriterion.TEXT_MAX_LENGTH)
  private String scenario;

  @Size(max = AcceptanceCriterion.TEXT_MAX_LENGTH)
  private String expectedResult;

  @NotNull private SnowflakeId actorEmployeeId;
}
