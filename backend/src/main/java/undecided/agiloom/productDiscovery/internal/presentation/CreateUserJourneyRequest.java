package undecided.agiloom.productDiscovery.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import undecided.agiloom.productDiscovery.spi.UserJourney;
import undecided.supporting.snowflake.SnowflakeId;

/** ユーザージャーニー作成リクエスト（UC-DIS-019）。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class CreateUserJourneyRequest {
  @NotNull private SnowflakeId personaId;

  @NotBlank
  @Size(max = UserJourney.TITLE_MAX_LENGTH)
  private String title;

  @Size(max = UserJourney.SCENE_MAX_LENGTH)
  private String scene;

  @NotBlank
  @Size(max = UserJourney.ACTION_MAX_LENGTH)
  private String action;

  @NotBlank
  @Size(max = UserJourney.PROBLEM_MAX_LENGTH)
  private String problem;

  @Size(max = UserJourney.EMOTION_MAX_LENGTH)
  private String emotion;

  @Size(max = UserJourney.OPPORTUNITY_MAX_LENGTH)
  private String opportunity;
}
