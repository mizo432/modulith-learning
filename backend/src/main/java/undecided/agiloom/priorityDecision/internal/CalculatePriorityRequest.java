package undecided.agiloom.priorityDecision.internal;

import jakarta.validation.constraints.NotBlank;
import java.util.Objects;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.supporting.snowflake.SnowflakeId;

/** 優先順位計算リクエスト（UC-PR-008 基本フロー2）。ID は文字列で受け取る。 */
@Data
@NoArgsConstructor
class CalculatePriorityRequest {

  /** 計算する従業員の ID（必須。チームの PO であることを検証する）。 */
  @NotBlank private @Nullable String actorEmployeeId;

  /**
   * リクエストをコマンドに変換する。Bean Validation で必須であることを確かめた後に呼ぶ。
   *
   * @throws NumberFormatException 操作者の ID が数値でない場合
   */
  CalculatePriorityCommand toCommand(SnowflakeId scrumTeamId) {
    return new CalculatePriorityCommand(
        scrumTeamId, RequestIds.of(Objects.requireNonNull(actorEmployeeId)));
  }
}
