package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.ProductGoalStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Goalレスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductGoalResponse {
  private SnowflakeId id;
  private SnowflakeId productVisionId;
  private String title;
  private String description;
  private LocalDate startDate;
  private LocalDate endDate;
  private ProductGoalStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
