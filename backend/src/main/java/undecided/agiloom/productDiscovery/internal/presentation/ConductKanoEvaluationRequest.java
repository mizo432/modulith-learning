package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.KanoAnswer;

/** Kano評価実施リクエスト（UC-DIS-023）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class ConductKanoEvaluationRequest {
  @NotEmpty private List<@NotNull @Valid KanoResponseRequest> responses;

  /** 1 回答（機能的質問への回答と非機能的質問への回答の対）。 */
  @Data
  @Builder
  @NoArgsConstructor
  @AllArgsConstructor
  public static class KanoResponseRequest {
    @NotNull private KanoAnswer functionalAnswer;

    @NotNull private KanoAnswer nonFunctionalAnswer;
  }
}
