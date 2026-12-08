package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.agiloom.productDiscovery.spi.HypothesisStatus;

/** 仮説更新リクエスト（UC-DIS-011）。関連課題は更新対象外のため持たない。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateHypothesisRequest {
  @NotBlank
  @Size(max = Hypothesis.TITLE_MAX_LENGTH)
  private String title;

  private String hypothesisContent;

  @NotBlank
  @Size(max = Hypothesis.VERIFICATION_METHOD_MAX_LENGTH)
  private String verificationMethod;

  @NotNull private HypothesisStatus status;
}
