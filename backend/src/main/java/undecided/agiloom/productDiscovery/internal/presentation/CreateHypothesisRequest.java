package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.Hypothesis;
import undecided.supporting.snowflake.SnowflakeId;

/** 仮説作成リクエスト（UC-DIS-010）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateHypothesisRequest {
  @NotNull private SnowflakeId issueId;

  @NotBlank
  @Size(max = Hypothesis.TITLE_MAX_LENGTH)
  private String title;

  private String hypothesisContent;

  @NotBlank
  @Size(max = Hypothesis.VERIFICATION_METHOD_MAX_LENGTH)
  private String verificationMethod;
}
