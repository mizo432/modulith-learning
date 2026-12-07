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
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;

/** Product Goal更新リクエスト（UC-DIS-005）。所属するProduct Visionの付け替えは認めない。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateProductGoalRequest {
  @NotBlank
  @Size(max = ProductGoal.TITLE_MAX_LENGTH)
  private String title;

  @NotBlank
  @Size(max = ProductGoal.DESCRIPTION_MAX_LENGTH)
  private String description;

  @NotNull private LocalDate startDate;

  @NotNull private LocalDate endDate;

  @NotNull private ProductGoalStatus status;
}
