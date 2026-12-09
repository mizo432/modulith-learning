package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.Impediment;

/** 障害登録リクエスト（UC-SP-009）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RegisterImpedimentRequest {

  /** 障害のタイトル（必須）。 */
  @NotBlank
  @Size(max = Impediment.TITLE_MAX_LENGTH)
  private @Nullable String title;

  /** 阻害要因（必須、UC-SP-009 制約1・2）。 */
  @NotBlank
  @Size(max = Impediment.DESCRIPTION_MAX_LENGTH)
  private @Nullable String description;

  /** 影響（必須、UC-SP-009 制約1）。 */
  @NotBlank
  @Size(max = Impediment.IMPACT_MAX_LENGTH)
  private @Nullable String impact;

  /** 担当者の従業員ID（任意）。 */
  private @Nullable String assigneeId;

  /** 障害を登録する従業員のID（必須、EVT-SP-008 の created_by）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
