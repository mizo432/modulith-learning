package undecided.agiloom.sprintExecution.internal.presentation;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.DailyScrum;

/** デイリースクラム記録リクエスト（UC-SP-016）。ID は JSON では文字列で受け取る。 */
@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RecordDailyScrumRequest {

  /** 昨日の作業（任意）。 */
  @Size(max = DailyScrum.YESTERDAY_WORK_MAX_LENGTH)
  private @Nullable String yesterdayWork;

  /** 今日の予定（任意）。 */
  @Size(max = DailyScrum.TODAY_WORK_MAX_LENGTH)
  private @Nullable String todayWork;

  /** 障害（任意）。 */
  @Size(max = DailyScrum.BLOCKERS_MAX_LENGTH)
  private @Nullable String blockers;

  /** Sprint Goal に向けた状況（必須、UC-SP-016 制約1・2）。 */
  @NotBlank
  @Size(max = DailyScrum.GOAL_STATUS_MAX_LENGTH)
  private @Nullable String goalStatus;

  /** 計画調整（任意）。 */
  @Size(max = DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH)
  private @Nullable String planAdjustment;

  /** 記録する開発チームメンバーの従業員ID（必須、EVT-SP-013 の created_by）。 */
  @NotBlank private @Nullable String actorEmployeeId;
}
