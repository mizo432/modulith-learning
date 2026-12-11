package undecided.agiloom.sprintExecution.internal.command;

import org.jspecify.annotations.Nullable;
import undecided.agiloom.sprintExecution.spi.DailyScrum;

/** デイリースクラムの記録の入力検証（UC-SP-016 代替フロー3a・制約1・2）。違反は IllegalArgumentException。 */
final class DailyScrumInputs {

  private static final String SUBJECT = "DailyScrum";

  private DailyScrumInputs() {}

  /** 状況は必須・空白のみ不可・最大 {@link DailyScrum#GOAL_STATUS_MAX_LENGTH} 文字。 */
  static String checkGoalStatus(@Nullable String goalStatus) {
    return TextInputs.required(
        goalStatus, DailyScrum.GOAL_STATUS_MAX_LENGTH, SUBJECT, "goalStatus");
  }

  /** 昨日の作業は任意・最大 {@link DailyScrum#YESTERDAY_WORK_MAX_LENGTH} 文字。 */
  static @Nullable String checkYesterdayWork(@Nullable String yesterdayWork) {
    return TextInputs.optional(
        yesterdayWork, DailyScrum.YESTERDAY_WORK_MAX_LENGTH, SUBJECT, "yesterdayWork");
  }

  /** 今日の予定は任意・最大 {@link DailyScrum#TODAY_WORK_MAX_LENGTH} 文字。 */
  static @Nullable String checkTodayWork(@Nullable String todayWork) {
    return TextInputs.optional(todayWork, DailyScrum.TODAY_WORK_MAX_LENGTH, SUBJECT, "todayWork");
  }

  /** 障害は任意・最大 {@link DailyScrum#BLOCKERS_MAX_LENGTH} 文字。 */
  static @Nullable String checkBlockers(@Nullable String blockers) {
    return TextInputs.optional(blockers, DailyScrum.BLOCKERS_MAX_LENGTH, SUBJECT, "blockers");
  }

  /** 計画調整は任意・最大 {@link DailyScrum#PLAN_ADJUSTMENT_MAX_LENGTH} 文字。 */
  static @Nullable String checkPlanAdjustment(@Nullable String planAdjustment) {
    return TextInputs.optional(
        planAdjustment, DailyScrum.PLAN_ADJUSTMENT_MAX_LENGTH, SUBJECT, "planAdjustment");
  }
}
