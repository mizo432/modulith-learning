package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import java.time.LocalDate;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.ProductGoal;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goal作成リクエスト（UC-DIS-004）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProductGoalRequest {
  @NotNull private SnowflakeId productVisionId;

  @NotBlank
  @Size(max = ProductGoal.TITLE_MAX_LENGTH)
  private String title;

  @NotBlank
  @Size(max = ProductGoal.DESCRIPTION_MAX_LENGTH)
  private String description;

  @NotNull private LocalDate startDate;

  @NotNull private LocalDate endDate;
}
