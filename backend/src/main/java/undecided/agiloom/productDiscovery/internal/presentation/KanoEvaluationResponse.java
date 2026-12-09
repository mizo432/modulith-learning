package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.productDiscovery.spi.KanoClassification;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano評価レスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class KanoEvaluationResponse {
  private SnowflakeId id;
  private SnowflakeId requestId;
  @Nullable private String questionId;
  private String functionalQuestion;
  private String nonFunctionalQuestion;
  @Nullable private Integer responseCount;
  @Nullable private KanoClassification classification;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
