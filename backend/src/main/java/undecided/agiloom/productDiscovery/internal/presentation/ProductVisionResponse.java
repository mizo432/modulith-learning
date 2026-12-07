package undecided.agiloom.productDiscovery.internal.presentation;

import java.time.LocalDateTime;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.ProductVisionStatus;
import undecided.supporting.snowflake.SnowflakeId;

/** Product Visionレスポンス。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ProductVisionResponse {
  private SnowflakeId id;
  private String targetUsers;
  private String problem;
  private String futureVision;
  private ProductVisionStatus status;
  private LocalDateTime createdAt;
  private LocalDateTime updatedAt;
}
