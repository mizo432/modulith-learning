package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.ImpedimentStatus;

/** 障害更新リクエスト（UC-SP-010）。全項目更新のため、担当を省略すると未割り当てにする。ID は文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class UpdateImpedimentRequest {

  /** 解消状況（必須、UC-SP-010 制約1）。 */
  @NotNull private @Nullable ImpedimentStatus status;

  /** 担当者の従業員ID（任意）。 */
  private @Nullable String assigneeId;

  /** 障害を更新する従業員のID（必須、EVT-SP-009 の updated_by）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
