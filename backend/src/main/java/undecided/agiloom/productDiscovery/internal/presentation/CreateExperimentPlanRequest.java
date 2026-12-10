package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.ExperimentPlan;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験計画作成リクエスト（UC-DIS-025）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateExperimentPlanRequest {
  @NotNull private SnowflakeId hypothesisId;

  @NotBlank
  @Size(max = ExperimentPlan.TITLE_MAX_LENGTH)
  private String title;

  /** 計画内容（目的・方法・期間を記述する）。 */
  @NotBlank private String planContent;
}
