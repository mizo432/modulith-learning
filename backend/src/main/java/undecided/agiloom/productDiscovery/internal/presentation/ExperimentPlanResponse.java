package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.ExperimentPlanStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** 実験計画レスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ExperimentPlanResponse {
  private SnowflakeId id;
  private SnowflakeId hypothesisId;
  private String title;
  private String planContent;
  @Nullable private String result;
  @Nullable private String learning;
  private ExperimentPlanStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
