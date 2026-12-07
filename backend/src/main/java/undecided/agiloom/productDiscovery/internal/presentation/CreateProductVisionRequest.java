package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.ProductVision;

/** Product Vision作成リクエスト（UC-DIS-001）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateProductVisionRequest {
  @NotBlank
  @Size(max = ProductVision.TARGET_USERS_MAX_LENGTH)
  private String targetUsers;

  @NotBlank
  @Size(max = ProductVision.PROBLEM_MAX_LENGTH)
  private String problem;

  @NotBlank
  @Size(max = ProductVision.FUTURE_VISION_MAX_LENGTH)
  private String futureVision;
}
