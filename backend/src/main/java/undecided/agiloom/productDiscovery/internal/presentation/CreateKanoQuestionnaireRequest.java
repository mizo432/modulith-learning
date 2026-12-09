package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.KanoEvaluation;
import undecided.supporting.snowflake.SnowflakeId;

/** Kano質問票作成リクエスト（UC-DIS-022）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateKanoQuestionnaireRequest {
  @NotNull private SnowflakeId requestId;

  @Size(max = KanoEvaluation.QUESTION_ID_MAX_LENGTH)
  private String questionId;

  @NotBlank private String functionalQuestion;

  @NotBlank private String nonFunctionalQuestion;
}
